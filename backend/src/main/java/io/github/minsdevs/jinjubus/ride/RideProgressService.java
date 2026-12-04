package io.github.minsdevs.jinjubus.ride;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.minsdevs.jinjubus.alert.RideAlertService;
import io.github.minsdevs.jinjubus.ride.RideRepository.Occurrence;
import io.github.minsdevs.jinjubus.ride.RideRepository.RideRow;
import io.github.minsdevs.jinjubus.ride.RideViews.RideProgress;
import io.github.minsdevs.jinjubus.transit.ArrivalService;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.SourceMode;
import io.github.minsdevs.jinjubus.transit.TransitViews.DataMeta;
import io.github.minsdevs.jinjubus.transit.TransitViews.FreshnessState;
import io.github.minsdevs.jinjubus.transit.TransitViews.NoticeCode;
import io.github.minsdevs.jinjubus.transit.VehiclePositionSource;
import io.github.minsdevs.jinjubus.transit.VehiclePositionSource.PositionSnapshot;
import io.github.minsdevs.jinjubus.transit.VehiclePositionSource.VehiclePosition;

/**
 * Ride 진행 정보와 하차 알림 연결(MIN-57). Data MIN-52의 후보·정류장 계산 규칙을 서버에 적용한다.
 * <ul>
 * <li>RIDING이고 차량이 정해진 Ride만 계산한다. LIVE Ride는 차량이 확정되지 않고(G1 FAIL_FOR_LIVE) LIVE 위치 원천도
 * 쓰지 않으므로 progress는 null이다.</li>
 * <li>선택한 차량만 차량번호로 찾는다. 원천에 없으면 VEHICLE_UNCERTAIN만 알리고 다른 차량으로 바꾸지 않는다.</li>
 * <li>원천 위치의 노선·방향이 Ride와 같아야 한다. 다르거나(반대 방향·다른 노선) 방향을 모르면 진행을 보류한다.</li>
 * <li>원천 정류장이 Ride 노선·방향의 occurrence 하나로 정해질 때만 currentSequence를 낸다. 재방문이면 원천 순서가
 * 있어야 한다(첫 occurrence를 임의로 고르지 않음).</li>
 * <li>남은 정류장 = 목적지 sequence − currentSequence. 목적지를 지났으면 숫자를 내지 않는다(0이나 절댓값으로 보정하지
 * 않음). 목적지 통과·차량 소실로 Ride를 자동 완료·취소하지 않는다.</li>
 * <li>원천 실패면 progress null이며 Ride는 그대로다. 관측 시각이 없거나 오래되면 FRESH가 아니므로 알림을 보내지 않는다.</li>
 * <li>위치 점프·역행 판정 기준은 미정(MIN-52 운영 policy null)이라 숫자 기준으로 거르지 않는다. 같은 기준 알림은
 * notification_delivery UNIQUE로 한 번만 나가므로 다시 앞 정류장이 보여도 지난 알림을 다시 보내지 않는다.</li>
 * <li>DEMO 전용: jinjubus.demo.seconds-per-stop(&gt;0)을 설정하면 고정 fixture 차량이 탑승 시각부터 그 초마다 한
 * 정류장씩 앞으로 간 것으로 계산한다(시연 영상용). 목적지에서 멈추며 LIVE에는 적용하지 않는다. 기본값 0은 기존 동작.</li>
 * </ul>
 */
@Service
class RideProgressService {

	private static final Logger log = LoggerFactory.getLogger(RideProgressService.class);

	private final RideRepository rides;

	private final VehiclePositionSource positions;

	private final ArrivalService arrivals;

	private final RideAlertService alerts;

	private final Clock clock;

	private final long demoSecondsPerStop;

	RideProgressService(RideRepository rides, VehiclePositionSource positions, ArrivalService arrivals,
			RideAlertService alerts, Clock clock, @Value("${jinjubus.demo.seconds-per-stop:0}") long demoSecondsPerStop) {
		this.rides = rides;
		this.positions = positions;
		this.arrivals = arrivals;
		this.alerts = alerts;
		this.clock = clock;
		this.demoSecondsPerStop = demoSecondsPerStop;
	}

	/** 탑승 직후 첫 진행 조회가 느리지 않도록 위치 원천을 미리 받아 둔다(결과는 무시). */
	void warm(RideRow ride) {
		if (ride == null || ride.vehicleId() == null) {
			return;
		}
		SourceMode mode = SourceMode.valueOf(ride.sourceMode());
		positions.warm(mode, ride.sourceRouteId(), ride.direction());
	}

	/** Ride 응답에 넣을 진행 정보. 계산할 근거가 없으면 null. */
	RideProgress progress(RideRow ride) {
		try {
			return evaluate(ride);
		}
		catch (ArrivalSourceException ex) {
			return null;
		}
	}

	/**
	 * 차량이 정해진 RIDING Ride 전체의 진행을 한 번 확인해 하차 알림 판단(RideAlertService)에 넘긴다.
	 * 스케줄러(jinjubus.progress.poll-enabled) 또는 테스트가 호출한다. 한 Ride의 원천 실패는 다른 Ride를 막지 않는다.
	 *
	 * @return 이번 확인에서 발송이 받아들여진 알림 수
	 */
	int poll() {
		int sent = 0;
		for (RideRow ride : rides.findRidingWithVehicle()) {
			RideProgress progress;
			try {
				progress = evaluate(ride);
			}
			catch (ArrivalSourceException ex) {
				log.info("Ride progress unavailable: ride={} reason={}", ride.id(), ex.kind());
				continue;
			}
			if (progress == null) {
				continue;
			}
			RideAlertService.Outcome outcome = alerts.onProgress(ride.id(), progress.remainingStops(),
					progress.meta().freshnessState());
			if (outcome == RideAlertService.Outcome.SENT) {
				sent++;
			}
		}
		return sent;
	}

	private RideProgress evaluate(RideRow ride) {
		if (!"RIDING".equals(ride.status()) || ride.vehicleId() == null || ride.vehicleNo() == null) {
			return null;
		}
		SourceMode mode = SourceMode.valueOf(ride.sourceMode());
		PositionSnapshot snapshot = positions.locate(mode, ride.sourceRouteId(), ride.direction(), ride.vehicleNo());
		if (snapshot == null) {
			return null;
		}
		FreshnessState freshness = arrivals.freshnessOf(snapshot.observedAt());
		List<NoticeCode> notices = new ArrayList<>();
		if (freshness == FreshnessState.STALE) {
			notices.add(NoticeCode.STALE_DATA);
		}
		Integer current = demoAdvance(mode, ride, currentSequence(ride, snapshot.position()));
		if (mode == SourceMode.LIVE) {
			// 원천 위치는 '마지막으로 지난 정류장'이라 1~2정거장 뒤처질 수 있다.
			// 도착지 정류장의 도착 예정(남은 정류장)을 함께 받아 더 앞선 값을 쓴다.
			Integer fromArrival = arrivals.remainingStopsFor(ride.routeId(), ride.direction(), ride.destination().stopId(), ride.vehicleNo());
			if (fromArrival != null) {
				int ahead = Math.max(0, ride.destination().sequence() - fromArrival);
				// 도착 예정은 원천마다 기준이 달라 한 번에 여러 정거장 앞서 나갈 수 있다. 1정거장까지만 반영한다.
				if (current == null || (ahead > current && ahead <= current + 1)) {
					current = ahead;
				}
			}
		}
		if (current == null) {
			notices.add(NoticeCode.VEHICLE_UNCERTAIN);
		}
		Integer remaining = current == null || current > ride.destination().sequence() ? null
				: ride.destination().sequence() - current;
		DataMeta meta = new DataMeta(mode, freshness, snapshot.observedAt(), snapshot.fetchedAt(), List.copyOf(notices));
		return new RideProgress(meta, current, remaining);
	}

	/** DEMO 시연 전용 진행(클래스 설명 참고). 근거 위치가 없으면 그대로 둔다. */
	private Integer demoAdvance(SourceMode mode, RideRow ride, Integer current) {
		if (mode != SourceMode.DEMO || demoSecondsPerStop <= 0 || current == null || ride.boardedAt() == null) {
			return current;
		}
		long elapsed = Duration.between(ride.boardedAt(), OffsetDateTime.now(clock)).getSeconds();
		if (elapsed <= 0) {
			return current;
		}
		return (int) Math.min((long) current + elapsed / demoSecondsPerStop, ride.destination().sequence());
	}

	private Integer currentSequence(RideRow ride, VehiclePosition position) {
		if (position == null || position.sourceStopId() == null
				|| !ride.sourceRouteId().equals(position.sourceRouteId())) {
			return null;
		}
		// 방향이 없으면 LIVE 위치 원천(계통이 한 방향)만 허용한다. DEMO는 방향을 모르면 보류한다.
		boolean liveWithoutDirection = position.direction() == null && "LIVE".equals(ride.sourceMode());
		if (position.direction() != null && !ride.direction().equals(position.direction())) {
			return null;
		}
		if (position.direction() == null && !liveWithoutDirection) {
			return null;
		}
		List<Occurrence> candidates = rides.occurrences(ride.routeId(), ride.direction(), position.sourceStopId());
		if (position.stopSequence() != null) {
			return candidates.stream()
				.filter(o -> o.sequence() == position.stopSequence())
				.findFirst()
				.map(Occurrence::sequence)
				.orElse(null);
		}
		return candidates.size() == 1 ? candidates.get(0).sequence() : null;
	}
}
