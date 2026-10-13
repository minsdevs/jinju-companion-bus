package io.github.minsdevs.jinjubus.transit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.transit.TransitViews.RouteStops;
import io.github.minsdevs.jinjubus.transit.TransitViews.StopArrivals;
import io.github.minsdevs.jinjubus.transit.TransitViews.StopList;

/**
 * 지도 홈·버스 비교·목적지 선택 화면의 조회 API(MIN-45). 모두 설치 토큰이 필요하다.
 */
@RestController
class TransitController {

	private final StopService stops;

	private final ArrivalService arrivals;

	TransitController(StopService stops, ArrivalService arrivals) {
		this.stops = stops;
		this.arrivals = arrivals;
	}

	@GetMapping("/api/v1/stops")
	StopList searchStops(@RequestParam String query, @RequestParam(required = false) Integer limit) {
		return stops.search(query, limit);
	}

	/** 기기 위치(lat·lng)는 이 요청 처리에만 쓰고 저장·로그하지 않는다. */
	@GetMapping("/api/v1/stops/nearby")
	StopList findNearbyStops(@RequestParam double lat, @RequestParam double lng,
			@RequestParam(required = false) Integer radiusM, @RequestParam(required = false) Integer limit) {
		return stops.nearby(lat, lng, radiusM, limit);
	}

	@GetMapping("/api/v1/stops/{stopId}/arrivals")
	StopArrivals getStopArrivals(@PathVariable String stopId) {
		return arrivals.arrivals(stopId);
	}

	@GetMapping("/api/v1/routes/{routeId}/stops")
	RouteStops getRouteStops(@PathVariable String routeId, @RequestParam String direction) {
		return stops.routeStops(routeId, direction);
	}
}
