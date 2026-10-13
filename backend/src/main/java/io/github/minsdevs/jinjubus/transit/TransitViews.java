package io.github.minsdevs.jinjubus.transit;

import java.time.OffsetDateTime;
import java.util.List;

import io.github.minsdevs.jinjubus.rating.RatingSummary;

/**
 * 정류장·노선·도착 조회 응답. 필드 이름과 null 규칙은 contracts/openapi.yaml을 따른다.
 * 계약상 필수 키는 값이 없어도 null로 내보낸다.
 */
public final class TransitViews {

	private TransitViews() {
	}

	public record Location(double lat, double lng) {

		public static Location of(Double lat, Double lng) {
			return lat == null || lng == null ? null : new Location(lat, lng);
		}
	}

	public record Stop(String stopId, String name, Location location, Integer distanceM) {
	}

	public record StopList(SourceMode sourceMode, List<Stop> items) {
	}

	/** label은 아직 원천에서 확인된 표시 문구가 없어 null이다(MIN-44). */
	public record Direction(String code, String label) {
	}

	public record RouteStopItem(String routeStopId, int sequence, String stopId, String name, Location location) {
	}

	public record RouteStops(String routeId, String routeNo, Direction direction, SourceMode sourceMode,
			List<RouteStopItem> stops) {
	}

	public record VehicleRef(String vehicleId, String vehicleNo) {
	}

	public record Arrival(String routeId, String routeNo, Direction direction, String boardingRouteStopId,
			Integer etaSeconds, Integer remainingStops, VehicleRef vehicle, VehicleMatch vehicleMatch,
			RatingSummary ratingSummary) {
	}

	public enum FreshnessState {
		FRESH, STALE, UNKNOWN
	}

	public enum NoticeCode {
		STALE_DATA, VEHICLE_UNCERTAIN
	}

	public record DataMeta(SourceMode sourceMode, FreshnessState freshnessState, OffsetDateTime observedAt,
			OffsetDateTime fetchedAt, List<NoticeCode> notices) {
	}

	public record StopArrivals(Stop stop, DataMeta meta, List<Arrival> arrivals) {
	}
}
