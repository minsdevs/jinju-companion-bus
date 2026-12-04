package io.github.minsdevs.jinjubus.ride;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.common.Ids;
import io.github.minsdevs.jinjubus.ride.RideRepository.KeyedRide;
import io.github.minsdevs.jinjubus.ride.RideRepository.NewRide;
import io.github.minsdevs.jinjubus.ride.RideRepository.RideRow;
import io.github.minsdevs.jinjubus.ride.RideRepository.RouteStopRef;
import io.github.minsdevs.jinjubus.ride.RideViews.Ride;
import io.github.minsdevs.jinjubus.transit.ArrivalService;
import io.github.minsdevs.jinjubus.transit.DataProperties;
import io.github.minsdevs.jinjubus.transit.SourceMode;
import io.github.minsdevs.jinjubus.transit.TransitViews.StopArrivals;
import io.github.minsdevs.jinjubus.transit.VehicleMatch;

/**
 * Ride(탑승) 상태 전이(MIN-49).
 *
 * <pre>
 * 요청          SELECTED          RIDING            COMPLETED  CANCELLED  EXPIRED
 * board         → RIDING          그대로(멱등)       409        409        409
 * complete      409(탑승 전)       → COMPLETED       그대로(멱등) 409        409
 * cancel        → CANCELLED       → CANCELLED       409        그대로(멱등) 409
 * destination   변경               변경               409        409        409
 * (시간 경과)    → EXPIRED*         -                 -          -          -
 * </pre>
 * * jinjubus.ride.selection-expires-after가 있을 때만. 모든 요청 처리 전에 만료 시각이 지난 선택을 EXPIRED로 바꾼다.
 * <ul>
 * <li>소유권: 다른 설치의 Ride는 404. 진행 중(SELECTED·RIDING) Ride는 설치당 1개(있으면 새 선택 409).</li>
 * <li>목적지를 지났거나 차량 정보가 사라졌다는 이유만으로 자동 완료·취소하지 않는다. 사용자가 complete/cancel로 끝낸다.
 * 중간 하차도 complete(COMPLETED), 잘못 고른 버스는 cancel(CANCELLED)이다.</li>
 * <li>차량: 앱이 보낸 candidateVehicleId는 서버가 원천 도착 정보에서 같은 노선·방향·탑승 위치의 CONFIRMED 후보로
 * 다시 확인될 때만 저장한다. 사용자가 임의 vehicleId로 평가 대상을 바꿀 수 없다.</li>
 * <li>탑승 확인 결과: 확인된 차량이 있으면 CONFIRMED, 없으면 UNCERTAIN. GPS가 가까워도 올리지 않고,
 * GPS가 반대 근거(CONTRADICTS)면 CONFIRMED를 UNCERTAIN으로 낮춘다.</li>
 * </ul>
 */
@Service
class RideService {

	private final RideRepository rides;

	private final ArrivalService arrivals;

	private final DataProperties data;

	private final RideProperties properties;

	private final GpsProperties gps;

	private final RideProgressService progress;

	private final Clock clock;

	private final boolean acceptUncertainVehicle;

	RideService(RideRepository rides, ArrivalService arrivals, DataProperties data, RideProperties properties,
			GpsProperties gps, RideProgressService progress, Clock clock,
			@org.springframework.beans.factory.annotation.Value("${jinjubus.live.accept-uncertain-vehicle:false}")
			boolean acceptUncertainVehicle) {
		this.rides = rides;
		this.arrivals = arrivals;
		this.data = data;
		this.properties = properties;
		this.gps = gps;
		this.progress = progress;
		this.clock = clock;
		this.acceptUncertainVehicle = acceptUncertainVehicle;
	}

	Created create(UUID installationId, UUID idempotencyKey, String boardingId, String destinationId,
			String candidateVehicleId) {
		OffsetDateTime now = now();
		rides.expireDue(installationId, now);
		byte[] hash = requestHash(boardingId, destinationId, candidateVehicleId);
		Optional<Created> replay = replay(installationId, idempotencyKey, hash);
		if (replay.isPresent()) {
			return replay.get();
		}

		String mode = data.sourceMode().name();
		RouteStopRef boarding = rides.findRouteStop(mode, Ids.parseOrNotFound(boardingId))
			.orElseThrow(ApiException::notFound);
		RouteStopRef destination = rides.findRouteStop(mode, Ids.parseOrNotFound(destinationId))
			.orElseThrow(ApiException::notFound);
		checkDestination(boarding, destination);
		Long vehicleId = verifiedCandidate(boarding, candidateVehicleId);
		OffsetDateTime expiresAt = properties.selectionExpiresAfter() == null ? null
				: now.plus(properties.selectionExpiresAfter());

		Optional<UUID> inserted = rides.insert(new NewRide(installationId, idempotencyKey, hash, mode,
				boarding.routeId(), boarding.direction(), boarding.id(), destination.id(), vehicleId, now, expiresAt));
		if (inserted.isPresent()) {
			Ride created = load(installationId, inserted.get());
			// 탑승 직후 첫 진행 조회가 TAGO 지연으로 멈추지 않게 미리 받아 둔다.
			Thread warmer = new Thread(() -> {
				try {
					progress.warm(rides.findActive(installationId).orElse(null));
				}
				catch (RuntimeException ex) {
					// 예열 실패는 기능에 영향을 주지 않는다.
				}
			}, "ride-warm");
			warmer.setDaemon(true);
			warmer.start();
			return new Created(created, true);
		}
		// 같은 키가 동시에 들어왔으면 그 결과를 돌려주고, 아니면 진행 중 Ride가 있는 것이다.
		return replay(installationId, idempotencyKey, hash)
			.orElseThrow(() -> ApiException.conflict("진행 중인 탑승이 있습니다."));
	}

	Optional<Ride> active(UUID installationId) {
		rides.expireDue(installationId, now());
		return rides.findActive(installationId).map(this::view);
	}

	Ride get(UUID installationId, String rideId) {
		rides.expireDue(installationId, now());
		return load(installationId, parseRideId(rideId));
	}

	Ride board(UUID installationId, String rideIdParam, String method, Double lat, Double lng, Double accuracyM) {
		UUID rideId = parseRideId(rideIdParam);
		OffsetDateTime now = now();
		rides.expireDue(installationId, now);
		RideRow ride = rides.findOwned(installationId, rideId).orElseThrow(ApiException::notFound);
		if ("RIDING".equals(ride.status())) {
			return view(ride);
		}
		if (!"SELECTED".equals(ride.status())) {
			throw ApiException.conflict("현재 상태에서 탑승 확인을 할 수 없습니다.");
		}
		GpsEvidence evidence = lat == null ? GpsEvidence.unavailable()
				: GpsEvidence.evaluate(lat, lng, accuracyM, ride.boarding().lat(), ride.boarding().lng(), gps);
		String result = ride.vehicleId() != null && !"CONTRADICTS".equals(evidence.evidence()) ? "CONFIRMED"
				: "UNCERTAIN";
		if (rides.board(installationId, rideId, method, result, evidence, now)) {
			return load(installationId, rideId);
		}
		return transitionLost(installationId, rideId, "RIDING", "현재 상태에서 탑승 확인을 할 수 없습니다.");
	}

	Ride complete(UUID installationId, String rideIdParam) {
		UUID rideId = parseRideId(rideIdParam);
		OffsetDateTime now = now();
		rides.expireDue(installationId, now);
		RideRow ride = rides.findOwned(installationId, rideId).orElseThrow(ApiException::notFound);
		if ("COMPLETED".equals(ride.status())) {
			return view(ride);
		}
		if (rides.complete(installationId, rideId, now)) {
			return load(installationId, rideId);
		}
		return transitionLost(installationId, rideId, "COMPLETED",
				"SELECTED".equals(ride.status()) ? "탑승 확인 전에는 하차할 수 없습니다. 잘못 고른 버스면 취소해 주세요."
						: "현재 상태에서 하차할 수 없습니다.");
	}

	Ride cancel(UUID installationId, String rideIdParam) {
		UUID rideId = parseRideId(rideIdParam);
		OffsetDateTime now = now();
		rides.expireDue(installationId, now);
		RideRow ride = rides.findOwned(installationId, rideId).orElseThrow(ApiException::notFound);
		if ("CANCELLED".equals(ride.status())) {
			return view(ride);
		}
		if (rides.cancel(installationId, rideId, now)) {
			return load(installationId, rideId);
		}
		return transitionLost(installationId, rideId, "CANCELLED", "이미 끝난 탑승은 취소할 수 없습니다.");
	}

	Ride changeDestination(UUID installationId, String rideIdParam, String destinationId) {
		UUID rideId = parseRideId(rideIdParam);
		OffsetDateTime now = now();
		rides.expireDue(installationId, now);
		RideRow ride = rides.findOwned(installationId, rideId).orElseThrow(ApiException::notFound);
		if (!"SELECTED".equals(ride.status()) && !"RIDING".equals(ride.status())) {
			throw ApiException.conflict("끝난 탑승의 목적지는 바꿀 수 없습니다.");
		}
		RouteStopRef destination = rides.findRouteStop(ride.sourceMode(), Ids.parseOrNotFound(destinationId))
			.orElseThrow(ApiException::notFound);
		RouteStopRef boarding = new RouteStopRef(ride.boarding().routeStopId(), ride.routeId(), ride.direction(),
				ride.boarding().sequence(), ride.boarding().stopId(), null, null);
		checkDestination(boarding, destination);
		if (destination.id() == ride.destination().routeStopId()) {
			return view(ride);
		}
		if (!rides.changeDestination(installationId, rideId, destination.id(), now)) {
			throw ApiException.conflict("끝난 탑승의 목적지는 바꿀 수 없습니다.");
		}
		return load(installationId, rideId);
	}

	/** 같은 노선·방향에서 탑승 정류장보다 뒤 순서만 목적지로 허용한다. */
	private static void checkDestination(RouteStopRef boarding, RouteStopRef destination) {
		if (boarding.routeId() != destination.routeId() || !boarding.direction().equals(destination.direction())) {
			throw ApiException.validation("destinationRouteStopId", "탑승한 노선·방향의 정류장이 아닙니다. 다른 노선을 선택해 주세요.");
		}
		if (destination.sequence() <= boarding.sequence()) {
			throw ApiException.validation("destinationRouteStopId", "탑승 정류장 이후의 정류장을 골라 주세요.");
		}
	}

	/** 원천 도착 정보에서 같은 노선·방향·탑승 위치의 CONFIRMED 후보로 다시 확인될 때만 차량을 저장한다. */
	private Long verifiedCandidate(RouteStopRef boarding, String candidateVehicleId) {
		if (candidateVehicleId == null) {
			return null;
		}
		boolean acceptUncertain = acceptUncertainVehicle && data.sourceMode() == SourceMode.LIVE;
		StopArrivals current;
		try {
			current = arrivals.arrivals(Ids.format(boarding.stopId()));
		}
		catch (ApiException ex) {
			// 원천 지연·실패면 확인할 수 없으므로 차량 없이 만든다(평가는 공개 집계 제외).
			return null;
		}
		String routeId = Ids.format(boarding.routeId());
		String boardingId = Ids.format(boarding.id());
		// 기본은 CONFIRMED만 차량으로 저장한다(G1). LIVE 진행 정보를 시험할 때만 플래그로 UNCERTAIN 후보도 저장한다.
		// 플래그를 켜도 판정 자체는 UNCERTAIN으로 남아 평가 공개 집계에는 쓰이지 않는다.
		boolean accepted = current.arrivals().stream()
			.anyMatch(a -> a.vehicle() != null
					&& candidateVehicleId.equals(a.vehicle().vehicleId()) && routeId.equals(a.routeId())
					&& a.direction() != null && boarding.direction().equals(a.direction().code())
					&& boardingId.equals(a.boardingRouteStopId())
					&& (a.vehicleMatch() == VehicleMatch.CONFIRMED
							|| (acceptUncertain && a.vehicleMatch() == VehicleMatch.UNCERTAIN)));
		return accepted ? Ids.parse(candidateVehicleId).getAsLong() : null;
	}

	private Optional<Created> replay(UUID installationId, UUID key, byte[] hash) {
		Optional<KeyedRide> existing = rides.findByIdempotencyKey(installationId, key);
		if (existing.isEmpty()) {
			return Optional.empty();
		}
		if (!Arrays.equals(existing.get().requestHash(), hash)) {
			throw ApiException.conflict("같은 요청 키로 다른 내용을 보냈습니다.");
		}
		return Optional.of(new Created(load(installationId, existing.get().id()), false));
	}

	/** 동시에 들어온 다른 요청이 먼저 상태를 바꾼 경우: 이미 목표 상태면 같은 결과, 아니면 409. */
	private Ride transitionLost(UUID installationId, UUID rideId, String target, String message) {
		RideRow now = rides.findOwned(installationId, rideId).orElseThrow(ApiException::notFound);
		if (target.equals(now.status())) {
			return view(now);
		}
		throw ApiException.conflict(message);
	}

	private Ride load(UUID installationId, UUID rideId) {
		return rides.findOwned(installationId, rideId).map(this::view).orElseThrow(ApiException::notFound);
	}

	private Ride view(RideRow row) {
		return RideViews.view(row, clock.getZone(), progress.progress(row));
	}

	private OffsetDateTime now() {
		return OffsetDateTime.now(clock);
	}

	private static UUID parseRideId(String rideId) {
		try {
			return UUID.fromString(Objects.requireNonNull(rideId));
		}
		catch (IllegalArgumentException | NullPointerException ex) {
			throw ApiException.notFound();
		}
	}

	private static byte[] requestHash(String boarding, String destination, String candidate) {
		String canonical = boarding + "\n" + destination + "\n" + (candidate == null ? "" : candidate);
		try {
			return MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	record Created(Ride ride, boolean created) {
	}
}
