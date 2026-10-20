package io.github.minsdevs.jinjubus.ride;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

import io.github.minsdevs.jinjubus.common.Ids;
import io.github.minsdevs.jinjubus.ride.RideRepository.RideRow;
import io.github.minsdevs.jinjubus.ride.RideRepository.StopAt;
import io.github.minsdevs.jinjubus.transit.TransitViews.DataMeta;
import io.github.minsdevs.jinjubus.transit.TransitViews.Direction;
import io.github.minsdevs.jinjubus.transit.TransitViews.Location;
import io.github.minsdevs.jinjubus.transit.TransitViews.VehicleRef;

/** Ride 응답(contracts/openapi.yaml의 Ride). */
public final class RideViews {

	private RideViews() {
	}

	public record Ride(UUID rideId, String status, String sourceMode, RouteRef route, RouteStopRef boarding,
			RouteStopRef destination, VehicleRef vehicle, Verification verification, RideProgress progress,
			RideRating rating, OffsetDateTime createdAt, OffsetDateTime expiresAt, OffsetDateTime boardedAt,
			OffsetDateTime endedAt) {
	}

	public record RouteRef(String routeId, String routeNo, Direction direction) {
	}

	public record RouteStopRef(String routeStopId, int sequence, String stopId, String name, Location location) {
	}

	public record Verification(String method, String result, String gpsEvidence) {
	}

	public record RideProgress(DataMeta meta, Integer currentSequence, Integer remainingStops) {
	}

	public record RideRating(boolean canSubmit, boolean submitted, Boolean publicEligible) {
	}

	public record ActiveRide(Ride ride) {
	}

	/**
	 * 평가가 공개 집계에 들어갈 수 있는 Ride인지. LIVE이고 차량이 CONFIRMED로 확인된 경우만.
	 * DEMO·차량 미확인(UNCERTAIN·UNMATCHED·탑승 확인 전)은 저장만 되고 공개 집계에서 빠진다.
	 */
	public static boolean publicEligible(String sourceMode, String verificationResult, Long vehicleId) {
		return "LIVE".equals(sourceMode) && "CONFIRMED".equals(verificationResult) && vehicleId != null;
	}

	/**
	 * @param progress RideProgressService가 계산한 진행 정보(MIN-57). RIDING이 아니거나 계산할 근거가 없으면 null이며
	 * 남은 정류장 수를 추측해 채우지 않는다.
	 */
	static Ride view(RideRow row, ZoneId zone, RideProgress progress) {
		boolean completed = "COMPLETED".equals(row.status());
		Boolean eligible = completed ? publicEligible(row.sourceMode(), row.verificationResult(), row.vehicleId()) : null;
		return new Ride(row.id(), row.status(), row.sourceMode(),
				new RouteRef(Ids.format(row.routeId()), row.routeNo(), new Direction(row.direction(), null)),
				stop(row.boarding()), stop(row.destination()),
				row.vehicleId() == null ? null : new VehicleRef(Ids.format(row.vehicleId()), row.vehicleNo()),
				new Verification(row.verificationMethod(), row.verificationResult(), row.gpsEvidence()), progress,
				new RideRating(completed && !row.rated(), row.rated(), eligible), at(row.createdAt(), zone),
				at(row.expiresAt(), zone), at(row.boardedAt(), zone), at(row.endedAt(), zone));
	}

	private static RouteStopRef stop(StopAt at) {
		return new RouteStopRef(Ids.format(at.routeStopId()), at.sequence(), Ids.format(at.stopId()), at.name(),
				Location.of(at.lat(), at.lng()));
	}

	private static OffsetDateTime at(OffsetDateTime time, ZoneId zone) {
		return time == null ? null : time.atZoneSameInstant(zone).toOffsetDateTime();
	}
}
