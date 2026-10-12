package io.github.minsdevs.jinjubus.ride;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.auth.InstallationTokenFilter;
import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.ride.RideViews.ActiveRide;
import io.github.minsdevs.jinjubus.ride.RideViews.Ride;

/**
 * 탑승 선택·확인·하차·취소·목적지 변경·복구 API(MIN-49). 상태 전이 표는 RideService 참고.
 * deviceLocation은 GPS 근거 계산에만 쓰고 좌표는 저장·로그하지 않는다.
 */
@RestController
class RideController {

	private static final String INSTALLATION = InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE;

	private final RideService rides;

	RideController(RideService rides) {
		this.rides = rides;
	}

	@PostMapping("/api/v1/rides")
	ResponseEntity<Ride> create(@RequestAttribute(INSTALLATION) String installationId,
			@RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
			@RequestBody(required = false) CreateRideRequest request) {
		UUID key = parseKey(idempotencyKey);
		if (request == null) {
			throw ApiException.validation("body", "요청 본문이 필요합니다.");
		}
		requireId("boardingRouteStopId", request.boardingRouteStopId());
		requireId("destinationRouteStopId", request.destinationRouteStopId());
		if (request.candidateVehicleId() != null) {
			requireId("candidateVehicleId", request.candidateVehicleId());
		}
		RideService.Created created = rides.create(UUID.fromString(installationId), key,
				request.boardingRouteStopId(), request.destinationRouteStopId(), request.candidateVehicleId());
		return ResponseEntity.status(created.created() ? HttpStatus.CREATED : HttpStatus.OK).body(created.ride());
	}

	@GetMapping("/api/v1/rides/active")
	ActiveRide active(@RequestAttribute(INSTALLATION) String installationId) {
		return new ActiveRide(rides.active(UUID.fromString(installationId)).orElse(null));
	}

	@GetMapping("/api/v1/rides/{rideId}")
	Ride get(@RequestAttribute(INSTALLATION) String installationId, @PathVariable String rideId) {
		return rides.get(UUID.fromString(installationId), rideId);
	}

	@PostMapping("/api/v1/rides/{rideId}/board")
	Ride board(@RequestAttribute(INSTALLATION) String installationId, @PathVariable String rideId,
			@RequestBody(required = false) BoardRideRequest request) {
		if (request == null || request.method() == null) {
			throw ApiException.validation("method", "필수 값입니다.");
		}
		if ("NFC".equals(request.method())) {
			throw ApiException.validation("method", "NFC 확인은 아직 지원하지 않습니다(P1). USER_CONFIRM으로 보내 주세요.");
		}
		if (!"USER_CONFIRM".equals(request.method())) {
			throw ApiException.validation("method", "USER_CONFIRM이어야 합니다.");
		}
		DeviceLocation location = request.deviceLocation();
		if (location != null) {
			if (location.lat() == null || !Double.isFinite(location.lat()) || location.lat() < -90 || location.lat() > 90) {
				throw ApiException.validation("deviceLocation.lat", "-90~90 사이 값이어야 합니다.");
			}
			if (location.lng() == null || !Double.isFinite(location.lng()) || location.lng() < -180
					|| location.lng() > 180) {
				throw ApiException.validation("deviceLocation.lng", "-180~180 사이 값이어야 합니다.");
			}
			if (location.accuracyM() == null || !Double.isFinite(location.accuracyM()) || location.accuracyM() < 0) {
				throw ApiException.validation("deviceLocation.accuracyM", "0 이상이어야 합니다.");
			}
		}
		return rides.board(UUID.fromString(installationId), rideId, request.method(),
				location == null ? null : location.lat(), location == null ? null : location.lng(),
				location == null ? null : location.accuracyM());
	}

	@PostMapping("/api/v1/rides/{rideId}/complete")
	Ride complete(@RequestAttribute(INSTALLATION) String installationId, @PathVariable String rideId) {
		return rides.complete(UUID.fromString(installationId), rideId);
	}

	@PostMapping("/api/v1/rides/{rideId}/cancel")
	Ride cancel(@RequestAttribute(INSTALLATION) String installationId, @PathVariable String rideId) {
		return rides.cancel(UUID.fromString(installationId), rideId);
	}

	@PatchMapping("/api/v1/rides/{rideId}/destination")
	Ride changeDestination(@RequestAttribute(INSTALLATION) String installationId, @PathVariable String rideId,
			@RequestBody(required = false) DestinationRequest request) {
		if (request == null) {
			throw ApiException.validation("destinationRouteStopId", "필수 값입니다.");
		}
		requireId("destinationRouteStopId", request.destinationRouteStopId());
		return rides.changeDestination(UUID.fromString(installationId), rideId, request.destinationRouteStopId());
	}

	private static UUID parseKey(String value) {
		try {
			if (value == null) {
				throw new IllegalArgumentException();
			}
			return UUID.fromString(value.strip());
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.validation("Idempotency-Key", "요청마다 만든 UUID가 필요합니다.");
		}
	}

	private static void requireId(String field, String value) {
		if (value == null || value.isEmpty() || value.length() > 64) {
			throw ApiException.validation(field, "1~64자 ID가 필요합니다.");
		}
	}

	record CreateRideRequest(String boardingRouteStopId, String destinationRouteStopId, String candidateVehicleId) {
	}

	record BoardRideRequest(String method, DeviceLocation deviceLocation) {
	}

	record DeviceLocation(Double lat, Double lng, Double accuracyM) {
	}

	record DestinationRequest(String destinationRouteStopId) {
	}
}
