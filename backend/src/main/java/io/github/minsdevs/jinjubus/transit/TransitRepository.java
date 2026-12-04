package io.github.minsdevs.jinjubus.transit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 정류장·노선·차량 읽기 전용 조회. 모든 조회는 source_mode로 LIVE/DEMO를 나눈다.
 */
@Repository
class TransitRepository {

	/** 지구 평균 반지름(m). 근처 정류장 거리 계산용. */
	private static final double EARTH_RADIUS_M = 6_371_008.8;

	private final JdbcClient jdbc;

	TransitRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<StopRow> searchStops(SourceMode mode, String query, int limit) {
		String escaped = query.replace("!", "!!").replace("%", "!%").replace("_", "!_");
		return jdbc.sql("""
				SELECT id, source_stop_id, name, latitude, longitude, NULL::double precision AS distance_m
				FROM jinjubus.stop
				WHERE source_mode = :mode AND name ILIKE :contains ESCAPE '!'
				ORDER BY (name = :query) DESC, (name ILIKE :prefix ESCAPE '!') DESC, name, id
				LIMIT :limit
				""")
			.param("mode", mode.name())
			.param("query", query)
			.param("contains", "%" + escaped + "%")
			.param("prefix", escaped + "%")
			.param("limit", limit)
			.query(TransitRepository::stopRow)
			.list();
	}

	/** 반경 안의 정류장을 가까운 순서로. 좌표가 없는 정류장은 제외한다. 기기 위치는 저장하지 않는다. */
	List<StopRow> nearbyStops(SourceMode mode, double lat, double lng, int radiusM, int limit) {
		// 위도 1도 ≈ 111.32km. 반경보다 넉넉한 위도 범위로 먼저 거른다.
		double latMargin = radiusM / 111_320.0 + 0.001;
		return jdbc.sql("""
				SELECT * FROM (
					SELECT id, source_stop_id, name, latitude, longitude,
						2 * :r * asin(sqrt(
							power(sin(radians(latitude - :lat) / 2), 2)
							+ cos(radians(:lat)) * cos(radians(latitude)) * power(sin(radians(longitude - :lng) / 2), 2)
						)) AS distance_m
					FROM jinjubus.stop
					WHERE source_mode = :mode AND latitude IS NOT NULL
						AND latitude BETWEEN :minLat AND :maxLat
				) near
				WHERE distance_m <= :radius
				ORDER BY distance_m, id
				LIMIT :limit
				""")
			.param("mode", mode.name())
			.param("r", EARTH_RADIUS_M)
			.param("lat", lat)
			.param("lng", lng)
			.param("minLat", lat - latMargin)
			.param("maxLat", lat + latMargin)
			.param("radius", radiusM)
			.param("limit", limit)
			.query(TransitRepository::stopRow)
			.list();
	}

	Optional<StopRow> findStop(SourceMode mode, long stopId) {
		return jdbc.sql("""
				SELECT id, source_stop_id, name, latitude, longitude, NULL::double precision AS distance_m
				FROM jinjubus.stop WHERE id = :id AND source_mode = :mode
				""").param("id", stopId).param("mode", mode.name()).query(TransitRepository::stopRow).optional();
	}

	Optional<RouteRow> findRoute(SourceMode mode, long routeId) {
		return jdbc.sql("""
				SELECT id, source_route_id, route_no FROM jinjubus.route WHERE id = :id AND source_mode = :mode
				""").param("id", routeId).param("mode", mode.name()).query(TransitRepository::routeRow).optional();
	}

	List<RouteRow> findRoutesBySourceIds(SourceMode mode, Collection<String> sourceRouteIds) {
		if (sourceRouteIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				SELECT id, source_route_id, route_no FROM jinjubus.route
				WHERE source_mode = :mode AND source_route_id IN (:ids)
				""").param("mode", mode.name()).param("ids", sourceRouteIds).query(TransitRepository::routeRow).list();
	}

	List<RouteStopRow> routeStops(long routeId, String direction) {
		return jdbc.sql("""
				SELECT rs.id, rs.route_id, rs.direction, rs.stop_sequence,
					s.id AS stop_id, s.name, s.latitude, s.longitude
				FROM jinjubus.route_stop rs JOIN jinjubus.stop s ON s.id = rs.stop_id
				WHERE rs.route_id = :route AND rs.direction = :direction
				ORDER BY rs.stop_sequence
				""").param("route", routeId).param("direction", direction).query(TransitRepository::routeStopRow).list();
	}

	/** 이 정류장을 지나는 모든 (노선, 방향, 순서). 같은 노선·방향에서 두 번 지나면 두 행이다. */
	List<RouteStopRow> occurrencesAt(long stopId) {
		return jdbc.sql("""
				SELECT rs.id, rs.route_id, rs.direction, rs.stop_sequence,
					s.id AS stop_id, s.name, s.latitude, s.longitude
				FROM jinjubus.route_stop rs JOIN jinjubus.stop s ON s.id = rs.stop_id
				WHERE rs.stop_id = :stop
				""").param("stop", stopId).query(TransitRepository::routeStopRow).list();
	}

	/** 노선별로 DB에 등록된(검증된) 방향 값. */
	List<RouteDirection> directionsOf(Collection<Long> routeIds) {
		if (routeIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("SELECT DISTINCT route_id, direction FROM jinjubus.route_stop WHERE route_id IN (:ids)")
			.param("ids", routeIds)
			.query((rs, n) -> new RouteDirection(rs.getLong("route_id"), rs.getString("direction")))
			.list();
	}

	List<VehicleRow> findVehiclesByNo(SourceMode mode, Collection<String> vehicleNos) {
		if (vehicleNos.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				SELECT id, vehicle_no FROM jinjubus.vehicle WHERE source_mode = :mode AND vehicle_no IN (:nos)
				""").param("mode", mode.name()).param("nos", vehicleNos)
			.query((rs, n) -> new VehicleRow(rs.getLong("id"), rs.getString("vehicle_no")))
			.list();
	}

	/** LIVE 도착 응답의 차량번호(vhno)를 차량 레코드로 확보한다. 없으면 만들고, 있으면 그대로 쓴다. */
	VehicleRow ensureVehicle(SourceMode mode, String vehicleNo) {
		jdbc.sql("""
				INSERT INTO jinjubus.vehicle(source_mode, vehicle_no) VALUES (:mode, :no)
				ON CONFLICT (source_mode, vehicle_no) DO NOTHING
				""").param("mode", mode.name()).param("no", vehicleNo).update();
		return findVehiclesByNo(mode, List.of(vehicleNo)).stream()
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("차량 레코드를 확보하지 못했습니다"));
	}

	private static StopRow stopRow(ResultSet rs, int rowNum) throws SQLException {
		return new StopRow(rs.getLong("id"), rs.getString("source_stop_id"), rs.getString("name"),
				rs.getObject("latitude", Double.class), rs.getObject("longitude", Double.class),
				rs.getObject("distance_m", Double.class));
	}

	private static RouteRow routeRow(ResultSet rs, int rowNum) throws SQLException {
		return new RouteRow(rs.getLong("id"), rs.getString("source_route_id"), rs.getString("route_no"));
	}

	private static RouteStopRow routeStopRow(ResultSet rs, int rowNum) throws SQLException {
		return new RouteStopRow(rs.getLong("id"), rs.getLong("route_id"), rs.getString("direction"),
				rs.getInt("stop_sequence"), rs.getLong("stop_id"), rs.getString("name"),
				rs.getObject("latitude", Double.class), rs.getObject("longitude", Double.class));
	}

	record StopRow(long id, String sourceStopId, String name, Double lat, Double lng, Double distanceM) {
	}

	record RouteRow(long id, String sourceRouteId, String routeNo) {
	}

	/** 노선·방향의 정류장 순서와 원천 정류장 ID(계통 정류장 코드). TAGO 매핑에 쓴다. */
	List<RouteStopSource> routeStopSources(long routeId, String direction) {
		return jdbc.sql("""
				SELECT rs.stop_sequence, s.source_stop_id
				FROM jinjubus.route_stop rs JOIN jinjubus.stop s ON s.id = rs.stop_id
				WHERE rs.route_id = :route AND rs.direction = :direction
				ORDER BY rs.stop_sequence
				""").param("route", routeId).param("direction", direction)
			.query((rs, n) -> new RouteStopSource(rs.getInt("stop_sequence"), rs.getString("source_stop_id")))
			.list();
	}

	record RouteStopSource(int sequence, String sourceStopId) {
	}

	/** 정류장의 원천 ID(JINJU:stop:...). */
	String stopSourceId(long stopId) {
		return jdbc.sql("SELECT source_stop_id FROM jinjubus.stop WHERE id = :id")
			.param("id", stopId).query(String.class).optional().orElse(null);
	}

	record RouteStopRow(long id, long routeId, String direction, int sequence, long stopId, String stopName,
			Double lat, Double lng) {
	}

	record RouteDirection(long routeId, String direction) {
	}

	record VehicleRow(long id, String vehicleNo) {
	}
}
