package io.github.minsdevs.jinjubus.rating;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.common.Ids;
import io.github.minsdevs.jinjubus.transit.DataProperties;

/**
 * 차량(노선 기준) 평가 요약·상세 읽기(MIN-45 read 경로). 평가는 노선+차량 기준이라 routeId가 필수다.
 */
@RestController
class VehicleRatingController {

	private final RatingReadService ratings;

	private final RatingReadRepository repository;

	private final DataProperties data;

	VehicleRatingController(RatingReadService ratings, RatingReadRepository repository, DataProperties data) {
		this.ratings = ratings;
		this.repository = repository;
		this.data = data;
	}

	@GetMapping("/api/v1/vehicles/{vehicleId}/rating-summary")
	RatingSummary getVehicleRatingSummary(@PathVariable String vehicleId, @RequestParam String routeId) {
		Target target = target(vehicleId, routeId);
		return ratings.summary(target.vehicleId(), target.routeId());
	}

	@GetMapping("/api/v1/vehicles/{vehicleId}/ratings")
	RatingDetail getVehicleRatingDetail(@PathVariable String vehicleId, @RequestParam String routeId) {
		Target target = target(vehicleId, routeId);
		return ratings.detail(target.vehicleId(), target.routeId());
	}

	private Target target(String vehicleIdParam, String routeIdParam) {
		long vehicleId = Ids.parseOrNotFound(vehicleIdParam);
		long routeId = Ids.parseOrNotFound(routeIdParam);
		if (!repository.routeAndVehicleExist(data.sourceMode().name(), routeId, vehicleId)) {
			throw ApiException.notFound();
		}
		return new Target(vehicleId, routeId);
	}

	private record Target(long vehicleId, long routeId) {
	}
}
