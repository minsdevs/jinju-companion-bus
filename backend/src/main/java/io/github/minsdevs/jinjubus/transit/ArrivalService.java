package io.github.minsdevs.jinjubus.transit;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.common.Ids;
import io.github.minsdevs.jinjubus.rating.RatingReadService;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.SourceArrival;
import io.github.minsdevs.jinjubus.transit.TransitRepository.RouteDirection;
import io.github.minsdevs.jinjubus.transit.TransitRepository.RouteRow;
import io.github.minsdevs.jinjubus.transit.TransitRepository.RouteStopRow;
import io.github.minsdevs.jinjubus.transit.TransitRepository.StopRow;
import io.github.minsdevs.jinjubus.transit.TransitRepository.VehicleRow;
import io.github.minsdevs.jinjubus.transit.TransitViews.Arrival;
import io.github.minsdevs.jinjubus.transit.TransitViews.DataMeta;
import io.github.minsdevs.jinjubus.transit.TransitViews.Direction;
import io.github.minsdevs.jinjubus.transit.TransitViews.FreshnessState;
import io.github.minsdevs.jinjubus.transit.TransitViews.NoticeCode;
import io.github.minsdevs.jinjubus.transit.TransitViews.StopArrivals;
import io.github.minsdevs.jinjubus.transit.TransitViews.VehicleRef;

/**
 * 정류장 도착 예정(버스 비교 화면). 원천 값을 DB 기준으로 다시 확인한다.
 * <ul>
 * <li>DB에 없는 노선(미지원 노선)의 도착은 응답에서 뺀다. routeId를 만들어 채우지 않는다.</li>
 * <li>방향은 DB route_stop에 같은 (노선, 방향)이 있을 때만 검증된 방향으로 보고, 아니면 null.
 * 원천이 방향을 주지 않으면(진주 drctNm은 대응 미확인, MIN-63) 정적 seed에서 이 노선이 이 정류장을 한 번만 지날 때만
 * 그 occurrence의 방향·탑승 위치를 쓴다. 두 방향·재방문이면 null(원천 방향 이름으로 추측하지 않음, MIN-57).</li>
 * <li>탑승 위치(boardingRouteStopId)는 검증된 노선·방향에서 이 정류장의 occurrence가 하나로 정해질 때만.
 * 두 번 지나는데 원천이 순서를 알려주지 않으면 null(임의로 첫 occurrence를 고르지 않음).</li>
 * <li>DB에 없는 차량은 vehicle null이며 CONFIRMED도 UNCERTAIN으로 낮춘다. 평가 요약은 CONFIRMED에만 붙인다.</li>
 * <li>정렬: 같은 노선·방향끼리 묶고, 묶음은 가장 빠른 ETA 순, 묶음 안은 ETA 순. ETA를 모르면 뒤.</li>
 * </ul>
 */
@Service
public class ArrivalService {

	private final TransitRepository transit;

	private final ArrivalSource source;

	private final RatingReadService ratings;

	private final DataProperties properties;

	private final Clock clock;

	ArrivalService(TransitRepository transit, ArrivalSource source, RatingReadService ratings,
			DataProperties properties, Clock clock) {
		this.transit = transit;
		this.source = source;
		this.ratings = ratings;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * 특정 정류장 기준으로 그 차량이 도착하기까지 남은 정류장 수. 원천이 계산한 값을 그대로 쓴다.
	 * 진행 정보 보정용이며, 차량이 목록에 없으면 null.
	 */
	public Integer remainingStopsFor(long routeId, String direction, long stopId, String vehicleNo) {
		if (vehicleNo == null) {
			return null;
		}
		try {
			StopArrivals current = arrivals(Ids.format(stopId));
			String route = Ids.format(routeId);
			// 같은 차량 번호가 다른 노선·방향에도 있을 수 있으므로 노선과 방향까지 맞춘다.
			return current.arrivals().stream()
				.filter(a -> a.vehicle() != null && vehicleNo.equals(a.vehicle().vehicleNo()))
				.filter(a -> route.equals(a.routeId()))
				.filter(a -> a.direction() != null && direction.equals(a.direction().code()))
				.map(Arrival::remainingStops).filter(java.util.Objects::nonNull).findFirst().orElse(null);
		}
		catch (ApiException ex) {
			return null;
		}
	}

	public StopArrivals arrivals(String stopIdParam) {
		SourceMode mode = properties.sourceMode();
		StopRow stop = transit.findStop(mode, Ids.parseOrNotFound(stopIdParam)).orElseThrow(ApiException::notFound);
		ArrivalSnapshot snapshot = fetch(mode, stop.sourceStopId());

		List<SourceArrival> raw = snapshot.arrivals() == null ? List.of() : snapshot.arrivals();
		Map<String, RouteRow> routes = transit
			.findRoutesBySourceIds(mode, raw.stream().map(SourceArrival::sourceRouteId).filter(Objects::nonNull)
				.collect(Collectors.toSet()))
			.stream()
			.collect(Collectors.toMap(RouteRow::sourceRouteId, Function.identity()));
		Set<RouteDirection> knownDirections = new HashSet<>(
				transit.directionsOf(routes.values().stream().map(RouteRow::id).toList()));
		Map<RouteDirection, List<RouteStopRow>> occurrences = transit.occurrencesAt(stop.id())
			.stream()
			.collect(Collectors.groupingBy(o -> new RouteDirection(o.routeId(), o.direction())));
		Map<String, VehicleRow> vehicles = transit
			.findVehiclesByNo(mode, raw.stream().map(SourceArrival::vehicleNo).filter(Objects::nonNull)
				.collect(Collectors.toSet()))
			.stream()
			.collect(Collectors.toMap(VehicleRow::vehicleNo, Function.identity()));

		// LIVE는 원천이 차량번호(vhno)만 주므로 차량 레코드를 확보해 앱에 번호를 전달한다(확정 판정은 그대로 UNCERTAIN).
		if (mode == SourceMode.LIVE) {
			raw.stream()
				.filter(a -> a.vehicleNo() != null)
				.map(SourceArrival::vehicleNo).distinct()
				.filter(no -> !vehicles.containsKey(no))
				.forEach(no -> vehicles.put(no, transit.ensureVehicle(mode, no)));
		}

		List<Arrival> arrivals = new ArrayList<>();
		for (SourceArrival a : raw) {
			RouteRow route = routes.get(a.sourceRouteId());
			if (route == null) {
				continue;
			}
			Direction direction;
			String boarding;
			if (a.direction() == null) {
				RouteStopRow only = onlyOccurrence(route.id(), occurrences);
				direction = only == null ? null : new Direction(only.direction(), null);
				boarding = only == null ? null : Ids.format(only.id());
			}
			else {
				RouteDirection key = new RouteDirection(route.id(), a.direction());
				direction = knownDirections.contains(key) ? new Direction(a.direction(), null) : null;
				boarding = direction == null ? null : boardingOccurrence(occurrences.get(key), a.stopSequence());
			}

			VehicleRow vehicle = a.vehicleNo() == null ? null : vehicles.get(a.vehicleNo());
			VehicleMatch match = a.vehicleMatch() == null ? VehicleMatch.UNCERTAIN : a.vehicleMatch();
			if (match == VehicleMatch.CONFIRMED && vehicle == null) {
				match = VehicleMatch.UNCERTAIN;
			}
			VehicleRef vehicleRef = vehicle == null ? null : new VehicleRef(Ids.format(vehicle.id()), vehicle.vehicleNo());
			var summary = match == VehicleMatch.CONFIRMED ? ratings.summary(vehicle.id(), route.id()) : null;
			arrivals.add(new Arrival(Ids.format(route.id()), route.routeNo(), direction, boarding,
					nonNegative(a.etaSeconds()), nonNegative(a.remainingStops()), vehicleRef, match, summary));
		}

		FreshnessState freshness = freshnessOf(snapshot.observedAt());
		Set<NoticeCode> notices = new LinkedHashSet<>();
		if (freshness == FreshnessState.STALE) {
			notices.add(NoticeCode.STALE_DATA);
		}
		if (arrivals.stream().anyMatch(a -> a.vehicleMatch() != VehicleMatch.CONFIRMED)) {
			notices.add(NoticeCode.VEHICLE_UNCERTAIN);
		}
		DataMeta meta = new DataMeta(mode, freshness, snapshot.observedAt(), snapshot.fetchedAt(),
				List.copyOf(notices));
		return new StopArrivals(StopService.view(stop), meta, sortByEta(arrivals));
	}

	private ArrivalSnapshot fetch(SourceMode mode, String sourceStopId) {
		try {
			return source.fetch(mode, sourceStopId);
		}
		catch (ArrivalSourceException ex) {
			if (ex.kind() == ArrivalSourceException.Kind.RATE_LIMITED) {
				throw ApiException.rateLimited(Math.max(1, ex.retryAfterSeconds()));
			}
			throw ApiException.upstreamTimeout();
		}
	}

	/** 이 정류장에서 해당 노선의 occurrence가 (모든 방향을 합쳐) 하나뿐이면 그것, 아니면 null. */
	private static RouteStopRow onlyOccurrence(long routeId, Map<RouteDirection, List<RouteStopRow>> occurrences) {
		List<RouteStopRow> ofRoute = occurrences.values()
			.stream()
			.flatMap(List::stream)
			.filter(o -> o.routeId() == routeId)
			.toList();
		return ofRoute.size() == 1 ? ofRoute.get(0) : null;
	}

	private static String boardingOccurrence(List<RouteStopRow> candidates, Integer sequence) {
		if (candidates == null || candidates.isEmpty()) {
			return null;
		}
		if (sequence != null) {
			return candidates.stream()
				.filter(c -> c.sequence() == sequence)
				.findFirst()
				.map(c -> Ids.format(c.id()))
				.orElse(null);
		}
		return candidates.size() == 1 ? Ids.format(candidates.get(0).id()) : null;
	}

	/** 원천 관측 시각의 최신성. 관측 시각이나 jinjubus.data.stale-after가 없으면 UNKNOWN. */
	public FreshnessState freshnessOf(OffsetDateTime observedAt) {
		Duration staleAfter = properties.staleAfter();
		if (observedAt == null || staleAfter == null) {
			return FreshnessState.UNKNOWN;
		}
		Duration age = Duration.between(observedAt, OffsetDateTime.now(clock));
		return age.compareTo(staleAfter) > 0 ? FreshnessState.STALE : FreshnessState.FRESH;
	}

	private static Integer nonNegative(Integer value) {
		return value == null || value < 0 ? null : value;
	}

	private static List<Arrival> sortByEta(List<Arrival> arrivals) {
		Comparator<Integer> eta = Comparator.nullsLast(Comparator.naturalOrder());
		Map<String, Integer> groupFirstEta = new HashMap<>();
		for (Arrival a : arrivals) {
			groupFirstEta.merge(group(a), a.etaSeconds() == null ? Integer.MAX_VALUE : a.etaSeconds(), Math::min);
		}
		return arrivals.stream()
			.sorted(Comparator.<Arrival, Integer>comparing(a -> groupFirstEta.get(group(a)))
				.thenComparing(ArrivalService::group)
				.thenComparing(Arrival::etaSeconds, eta))
			.toList();
	}

	private static String group(Arrival a) {
		return a.routeId() + "|" + (a.direction() == null ? "" : a.direction().code());
	}
}
