package io.github.minsdevs.jinjubus.transit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.auth.InstallationTokenFilter;
import io.github.minsdevs.jinjubus.common.LimitProperties;
import io.github.minsdevs.jinjubus.common.RateLimiter;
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

	private final RateLimiter limiter;

	private final LimitProperties limits;

	TransitController(StopService stops, ArrivalService arrivals, RateLimiter limiter, LimitProperties limits) {
		this.stops = stops;
		this.arrivals = arrivals;
		this.limiter = limiter;
		this.limits = limits;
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

	/** 원천 호출로 이어지는 조회라 설치별 1분 조회 수를 제한한다(MIN-61, 429 RATE_LIMITED). */
	@GetMapping("/api/v1/stops/{stopId}/arrivals")
	StopArrivals getStopArrivals(@PathVariable String stopId,
			@RequestAttribute(InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE) String installationId) {
		limiter.check("arrivals:" + installationId, limits.arrivalsPerMinute());
		return arrivals.arrivals(stopId);
	}

	@GetMapping("/api/v1/routes/{routeId}/stops")
	RouteStops getRouteStops(@PathVariable String routeId, @RequestParam String direction) {
		return stops.routeStops(routeId, direction);
	}
}
