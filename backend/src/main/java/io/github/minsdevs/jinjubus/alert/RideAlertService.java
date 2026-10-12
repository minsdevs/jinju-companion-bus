package io.github.minsdevs.jinjubus.alert;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.minsdevs.jinjubus.alert.AlertRepository.Retry;
import io.github.minsdevs.jinjubus.alert.AlertRepository.RideTarget;
import io.github.minsdevs.jinjubus.alert.PushSender.PushMessage;
import io.github.minsdevs.jinjubus.alert.PushSender.SendResult;
import io.github.minsdevs.jinjubus.transit.TransitViews.FreshnessState;

/**
 * 서버 하차 알림(MIN-47). 진행 정보(남은 정류장 수)를 받을 때마다 호출한다.
 * 실제 진행 정보 수집은 MIN-52·57에서 연결하며, 지금은 고정 샘플로 시험한다.
 * <ul>
 * <li>RIDING Ride, FRESH 진행 정보(관측 시각 있고 오래되지 않음), 남은 정류장 수가 확인될 때만 판단한다.</li>
 * <li>남은 2 → 기준 2, 남은 1 이하 → 기준 1. 기준 2를 건너뛰면(3→1) 2는 SKIPPED, 1만 보낸다.</li>
 * <li>(ride, 기준)은 DB UNIQUE로 한 번만 만들어진다. 같은 관측이 반복·동시에 와도 한 번만 보낸다.</li>
 * <li>종료·취소된 Ride에는 새로 보내지도, 다시 보내지도 않는다.</li>
 * <li>일시적 실패(429·5xx·통신·MessageRateExceeded)는 RIDING인 동안 최대 횟수까지 다시 보낸다.
 * 더 급한 기준(1)이 이미 생겼으면 기준 2 재시도는 SKIPPED로 끝낸다.</li>
 * <li>푸시 토큰이 없으면 NO_PUSH_TOKEN, DeviceNotRegistered면 토큰을 무효로 표시하고 다시 보내지 않는다.</li>
 * </ul>
 */
@Service
public class RideAlertService {

	static final List<String> RETRYABLE_CODES = List.of("HTTP_429", "HTTP_500", "HTTP_502", "HTTP_503", "HTTP_504",
			"NETWORK", "INVALID_RESPONSE", "MessageRateExceeded");

	private static final Logger log = LoggerFactory.getLogger(RideAlertService.class);

	private final AlertRepository alerts;

	private final PushSender sender;

	private final PushProperties properties;

	private final Clock clock;

	RideAlertService(AlertRepository alerts, PushSender sender, PushProperties properties, Clock clock) {
		this.alerts = alerts;
		this.sender = sender;
		this.properties = properties;
		this.clock = clock;
	}

	public enum Outcome {
		/** 보낼 조건이 아님(종료된 Ride·오래된/모르는 진행 정보·남은 3 이상) */
		NOT_DUE,
		/** 이미 이 기준을 처리함(중복) */
		ALREADY_HANDLED, SENT, FAILED
	}

	/**
	 * @param remainingStops 목적지까지 남은 정류장 수. 모르면 null
	 * @param freshness 진행 정보의 최신성. FRESH가 아니면 보내지 않는다
	 */
	public Outcome onProgress(UUID rideId, Integer remainingStops, FreshnessState freshness) {
		Optional<RideTarget> ride = alerts.findRide(rideId);
		if (ride.isEmpty() || !"RIDING".equals(ride.get().status()) || freshness != FreshnessState.FRESH
				|| remainingStops == null || remainingStops < 0 || remainingStops > 2) {
			return Outcome.NOT_DUE;
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		int threshold = remainingStops <= 1 ? 1 : 2;
		if (threshold == 1) {
			alerts.skip(rideId, 2, now);
		}
		Optional<Long> delivery = alerts.claim(rideId, threshold, now);
		if (delivery.isEmpty()) {
			return Outcome.ALREADY_HANDLED;
		}
		return send(delivery.get(), rideId, threshold, remainingStops, ride.get().installationId());
	}

	/** 일시적 실패를 다시 보낸다. 스케줄러(jinjubus.push.retry-enabled) 또는 테스트가 호출한다. */
	public int retryFailed() {
		int sent = 0;
		for (Retry retry : alerts.retryable(RETRYABLE_CODES, properties.maxAttempts())) {
			if (!alerts.claimRetry(retry.id())) {
				continue;
			}
			if (retry.superseded()) {
				alerts.markSkipped(retry.id());
				continue;
			}
			if (send(retry.id(), retry.rideId(), retry.threshold(), retry.threshold(),
					retry.installationId()) == Outcome.SENT) {
				sent++;
			}
		}
		return sent;
	}

	private Outcome send(long deliveryId, UUID rideId, int threshold, int remainingStops, UUID installationId) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Optional<String> token = alerts.activePushToken(installationId);
		if (token.isEmpty()) {
			alerts.markFailed(deliveryId, "NO_PUSH_TOKEN", false, now);
			log.info("Ride alert not sent: ride={} threshold={} reason=NO_PUSH_TOKEN", rideId, threshold);
			return Outcome.FAILED;
		}
		SendResult result = sender.send(token.get(), message(rideId, threshold, remainingStops));
		if (result.accepted()) {
			alerts.markSent(deliveryId, result.ticketId(), now);
			log.info("Ride alert accepted by push provider: ride={} threshold={}", rideId, threshold);
			return Outcome.SENT;
		}
		if (result.deviceGone()) {
			alerts.invalidatePushToken(installationId, now);
		}
		alerts.markFailed(deliveryId, result.errorCode(), true, now);
		log.warn("Ride alert failed: ride={} threshold={} error={}", rideId, threshold, result.errorCode());
		return Outcome.FAILED;
	}

	/** data는 계약의 PushRideAlert와 같다. 문구는 표시용이며 앱은 data로만 분기한다. */
	static PushMessage message(UUID rideId, int threshold, int remainingStops) {
		String body = remainingStops <= 0 ? "내릴 정류장에 도착했어요. 하차를 준비해 주세요."
				: "내릴 정류장까지 " + remainingStops + "정류장 남았어요.";
		return new PushMessage("하차 알림", body, Map.of("type", "RIDE_STOP_ALERT", "rideId", rideId.toString(),
				"threshold", threshold, "remainingStops", remainingStops));
	}
}
