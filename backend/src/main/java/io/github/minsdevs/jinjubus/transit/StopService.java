package io.github.minsdevs.jinjubus.transit;

import java.util.List;

import org.springframework.stereotype.Service;

import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.common.Ids;
import io.github.minsdevs.jinjubus.transit.TransitRepository.RouteRow;
import io.github.minsdevs.jinjubus.transit.TransitRepository.RouteStopRow;
import io.github.minsdevs.jinjubus.transit.TransitRepository.StopRow;
import io.github.minsdevs.jinjubus.transit.TransitViews.Direction;
import io.github.minsdevs.jinjubus.transit.TransitViews.Location;
import io.github.minsdevs.jinjubus.transit.TransitViews.RouteStopItem;
import io.github.minsdevs.jinjubus.transit.TransitViews.RouteStops;
import io.github.minsdevs.jinjubus.transit.TransitViews.Stop;
import io.github.minsdevs.jinjubus.transit.TransitViews.StopList;

/**
 * 정류장 검색·근처 정류장·노선 경유 정류장. 값의 범위 검사는 계약(openapi.yaml)의 값과 같다.
 */
@Service
class StopService {

	static final int DEFAULT_LIMIT = 20;

	static final int MAX_LIMIT = 50;

	static final int DEFAULT_RADIUS_M = 500;

	static final int MIN_RADIUS_M = 50;

	static final int MAX_RADIUS_M = 1000;

	private static final int MAX_QUERY_LENGTH = 30;

	private final TransitRepository transit;

	private final DataProperties properties;

	StopService(TransitRepository transit, DataProperties properties) {
		this.transit = transit;
		this.properties = properties;
	}

	StopList search(String query, Integer limit) {
		String trimmed = query == null ? "" : query.strip();
		int length = trimmed.codePointCount(0, trimmed.length());
		if (length < 1 || length > MAX_QUERY_LENGTH) {
			throw ApiException.validation("query", "앞뒤 공백을 뺀 1~30자로 입력해 주세요.");
		}
		SourceMode mode = properties.sourceMode();
		return new StopList(mode, transit.searchStops(mode, trimmed, limit(limit)).stream().map(StopService::view).toList());
	}

	StopList nearby(double lat, double lng, Integer radiusM, Integer limit) {
		if (!Double.isFinite(lat) || lat < -90 || lat > 90) {
			throw ApiException.validation("lat", "-90~90 사이 값이어야 합니다.");
		}
		if (!Double.isFinite(lng) || lng < -180 || lng > 180) {
			throw ApiException.validation("lng", "-180~180 사이 값이어야 합니다.");
		}
		int radius = radiusM == null ? DEFAULT_RADIUS_M : radiusM;
		if (radius < MIN_RADIUS_M || radius > MAX_RADIUS_M) {
			throw ApiException.validation("radiusM", "50~1000 사이 값이어야 합니다.");
		}
		SourceMode mode = properties.sourceMode();
		return new StopList(mode,
				transit.nearbyStops(mode, lat, lng, radius, limit(limit)).stream().map(StopService::view).toList());
	}

	RouteStops routeStops(String routeIdParam, String direction) {
		if (direction == null || direction.isEmpty()) {
			throw ApiException.validation("direction", "확인된 방향 코드가 필요합니다.");
		}
		SourceMode mode = properties.sourceMode();
		RouteRow route = transit.findRoute(mode, Ids.parseOrNotFound(routeIdParam)).orElseThrow(ApiException::notFound);
		List<RouteStopRow> stops = transit.routeStops(route.id(), direction);
		if (stops.isEmpty()) {
			// 이 노선에 없는(검증되지 않은) 방향
			throw ApiException.notFound();
		}
		return new RouteStops(Ids.format(route.id()), route.routeNo(), new Direction(direction, null), mode,
				stops.stream()
					.map(s -> new RouteStopItem(Ids.format(s.id()), s.sequence(), Ids.format(s.stopId()), s.stopName(),
							Location.of(s.lat(), s.lng())))
					.toList());
	}

	static Stop view(StopRow row) {
		Integer distance = row.distanceM() == null ? null : (int) Math.round(row.distanceM());
		return new Stop(Ids.format(row.id()), row.name(), Location.of(row.lat(), row.lng()), distance);
	}

	private static int limit(Integer limit) {
		int value = limit == null ? DEFAULT_LIMIT : limit;
		if (value < 1 || value > MAX_LIMIT) {
			throw ApiException.validation("limit", "1~50 사이 값이어야 합니다.");
		}
		return value;
	}
}
