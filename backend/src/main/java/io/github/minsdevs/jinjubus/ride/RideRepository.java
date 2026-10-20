package io.github.minsdevs.jinjubus.ride;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Ride 읽기·상태 전이. 모든 조회·변경은 installation_id 조건을 함께 건다(다른 설치의 Ride는 없는 것과 같음).
 * 상태 전이는 "현재 상태가 허용 목록일 때만" 바꾸는 한 번의 UPDATE라 동시 요청에도 한 번만 적용된다.
 */
@Repository
class RideRepository {

	private static final String SELECT_RIDE = """
			SELECT d.id, d.source_mode, d.status, d.route_id, r.route_no, r.source_route_id, d.direction,
				b.id AS b_id, b.stop_sequence AS b_seq, bs.id AS b_stop, bs.name AS b_name,
				bs.latitude AS b_lat, bs.longitude AS b_lng,
				t.id AS t_id, t.stop_sequence AS t_seq, ts.id AS t_stop, ts.name AS t_name,
				ts.latitude AS t_lat, ts.longitude AS t_lng,
				d.vehicle_id, v.vehicle_no, d.verification_method, d.verification_result, d.gps_evidence,
				d.created_at, d.expires_at, d.boarded_at, d.ended_at,
				EXISTS (SELECT 1 FROM jinjubus.rating x WHERE x.ride_id = d.id) AS rated
			FROM jinjubus.ride d
			JOIN jinjubus.route r ON r.id = d.route_id
			JOIN jinjubus.route_stop b ON b.id = d.boarding_route_stop_id
			JOIN jinjubus.stop bs ON bs.id = b.stop_id
			JOIN jinjubus.route_stop t ON t.id = d.destination_route_stop_id
			JOIN jinjubus.stop ts ON ts.id = t.stop_id
			LEFT JOIN jinjubus.vehicle v ON v.id = d.vehicle_id
			""";

	private final JdbcClient jdbc;

	RideRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Optional<RouteStopRef> findRouteStop(String sourceMode, long routeStopId) {
		return jdbc.sql("""
				SELECT rs.id, rs.route_id, rs.direction, rs.stop_sequence, rs.stop_id, s.latitude, s.longitude
				FROM jinjubus.route_stop rs
				JOIN jinjubus.route r ON r.id = rs.route_id
				JOIN jinjubus.stop s ON s.id = rs.stop_id
				WHERE rs.id = :id AND r.source_mode = :mode
				""").param("id", routeStopId).param("mode", sourceMode)
			.query((rs, n) -> new RouteStopRef(rs.getLong("id"), rs.getLong("route_id"), rs.getString("direction"),
					rs.getInt("stop_sequence"), rs.getLong("stop_id"), rs.getObject("latitude", Double.class),
					rs.getObject("longitude", Double.class)))
			.optional();
	}

	/** 진행 중 Ride가 있거나 같은 요청 키가 이미 있으면 아무것도 넣지 않고 비어 있다. */
	Optional<UUID> insert(NewRide ride) {
		return jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, vehicle_id,
					created_at, updated_at, expires_at)
				VALUES (:installation, :key, :hash, :mode, :route, :direction, :boarding, :destination, :vehicle,
					:now, :now, :expiresAt)
				ON CONFLICT DO NOTHING
				RETURNING id
				""")
			.param("installation", ride.installationId()).param("key", ride.idempotencyKey())
			.param("hash", ride.requestHash()).param("mode", ride.sourceMode()).param("route", ride.routeId())
			.param("direction", ride.direction()).param("boarding", ride.boardingRouteStopId())
			.param("destination", ride.destinationRouteStopId()).param("vehicle", ride.vehicleId())
			.param("now", ride.now()).param("expiresAt", ride.expiresAt())
			.query(UUID.class)
			.optional();
	}

	Optional<KeyedRide> findByIdempotencyKey(UUID installationId, UUID key) {
		return jdbc.sql("""
				SELECT id, create_request_hash FROM jinjubus.ride
				WHERE installation_id = :installation AND create_idempotency_key = :key
				""").param("installation", installationId).param("key", key)
			.query((rs, n) -> new KeyedRide(rs.getObject("id", UUID.class), rs.getBytes("create_request_hash")))
			.optional();
	}

	Optional<RideRow> findOwned(UUID installationId, UUID rideId) {
		return jdbc.sql(SELECT_RIDE + " WHERE d.id = :ride AND d.installation_id = :installation")
			.param("ride", rideId).param("installation", installationId)
			.query(RideRepository::rideRow)
			.optional();
	}

	Optional<RideRow> findActive(UUID installationId) {
		return jdbc.sql(SELECT_RIDE + " WHERE d.installation_id = :installation AND d.status IN ('SELECTED', 'RIDING')")
			.param("installation", installationId)
			.query(RideRepository::rideRow)
			.optional();
	}

	/**
	 * 진행 정보 확인 대상(MIN-57): 차량이 정해진 RIDING Ride 전체. 서버 내부 스케줄러만 쓰며 API 응답에 쓰지 않는다.
	 */
	List<RideRow> findRidingWithVehicle() {
		return jdbc.sql(SELECT_RIDE + " WHERE d.status = 'RIDING' AND d.vehicle_id IS NOT NULL ORDER BY d.boarded_at, d.id")
			.query(RideRepository::rideRow)
			.list();
	}

	/** Ride 노선·방향에서 원천 정류장 ID가 같은 occurrence들(재방문이면 여러 행). */
	List<Occurrence> occurrences(long routeId, String direction, String sourceStopId) {
		return jdbc.sql("""
				SELECT rs.id, rs.stop_sequence FROM jinjubus.route_stop rs JOIN jinjubus.stop s ON s.id = rs.stop_id
				WHERE rs.route_id = :route AND rs.direction = :direction AND s.source_stop_id = :stop
				ORDER BY rs.stop_sequence
				""").param("route", routeId).param("direction", direction).param("stop", sourceStopId)
			.query((rs, n) -> new Occurrence(rs.getLong("id"), rs.getInt("stop_sequence")))
			.list();
	}

	/** 만료 시각이 지난 SELECTED를 EXPIRED로 바꾼다. 탑승하지 않은 선택만 대상이다. */
	int expireDue(UUID installationId, OffsetDateTime now) {
		return jdbc.sql("""
				UPDATE jinjubus.ride SET status = 'EXPIRED', ended_at = :now, updated_at = :now
				WHERE installation_id = :installation AND status = 'SELECTED'
					AND expires_at IS NOT NULL AND expires_at <= :now
				""").param("installation", installationId).param("now", now).update();
	}

	boolean board(UUID installationId, UUID rideId, String method, String result, GpsEvidence gps,
			OffsetDateTime now) {
		return jdbc.sql("""
				UPDATE jinjubus.ride SET status = 'RIDING', boarded_at = :now, updated_at = :now,
					verification_method = :method, verification_result = :result,
					gps_evidence = :gps, gps_checked_at = :now, gps_distance_m = :distance, gps_accuracy_m = :accuracy
				WHERE id = :ride AND installation_id = :installation AND status = 'SELECTED'
				""").param("ride", rideId).param("installation", installationId).param("method", method)
			.param("result", result).param("gps", gps.evidence()).param("distance", gps.distanceM())
			.param("accuracy", gps.accuracyM()).param("now", now)
			.update() == 1;
	}

	boolean complete(UUID installationId, UUID rideId, OffsetDateTime now) {
		return jdbc.sql("""
				UPDATE jinjubus.ride SET status = 'COMPLETED', ended_at = :now, updated_at = :now
				WHERE id = :ride AND installation_id = :installation AND status = 'RIDING'
				""").param("ride", rideId).param("installation", installationId).param("now", now).update() == 1;
	}

	boolean cancel(UUID installationId, UUID rideId, OffsetDateTime now) {
		return jdbc.sql("""
				UPDATE jinjubus.ride SET status = 'CANCELLED', ended_at = :now, updated_at = :now
				WHERE id = :ride AND installation_id = :installation AND status IN ('SELECTED', 'RIDING')
				""").param("ride", rideId).param("installation", installationId).param("now", now).update() == 1;
	}

	boolean changeDestination(UUID installationId, UUID rideId, long destinationRouteStopId, OffsetDateTime now) {
		return jdbc.sql("""
				UPDATE jinjubus.ride SET destination_route_stop_id = :destination, updated_at = :now
				WHERE id = :ride AND installation_id = :installation AND status IN ('SELECTED', 'RIDING')
				""").param("ride", rideId).param("installation", installationId)
			.param("destination", destinationRouteStopId).param("now", now).update() == 1;
	}

	private static RideRow rideRow(ResultSet rs, int rowNum) throws SQLException {
		return new RideRow(rs.getObject("id", UUID.class), rs.getString("source_mode"), rs.getString("status"),
				rs.getLong("route_id"), rs.getString("route_no"), rs.getString("source_route_id"),
				rs.getString("direction"),
				new StopAt(rs.getLong("b_id"), rs.getInt("b_seq"), rs.getLong("b_stop"), rs.getString("b_name"),
						rs.getObject("b_lat", Double.class), rs.getObject("b_lng", Double.class)),
				new StopAt(rs.getLong("t_id"), rs.getInt("t_seq"), rs.getLong("t_stop"), rs.getString("t_name"),
						rs.getObject("t_lat", Double.class), rs.getObject("t_lng", Double.class)),
				rs.getObject("vehicle_id", Long.class), rs.getString("vehicle_no"),
				rs.getString("verification_method"), rs.getString("verification_result"),
				rs.getString("gps_evidence"), rs.getObject("created_at", OffsetDateTime.class),
				rs.getObject("expires_at", OffsetDateTime.class), rs.getObject("boarded_at", OffsetDateTime.class),
				rs.getObject("ended_at", OffsetDateTime.class), rs.getBoolean("rated"));
	}

	record RouteStopRef(long id, long routeId, String direction, int sequence, long stopId, Double lat, Double lng) {
	}

	record NewRide(UUID installationId, UUID idempotencyKey, byte[] requestHash, String sourceMode, long routeId,
			String direction, long boardingRouteStopId, long destinationRouteStopId, Long vehicleId,
			OffsetDateTime now, OffsetDateTime expiresAt) {
	}

	record KeyedRide(UUID id, byte[] requestHash) {
	}

	record Occurrence(long routeStopId, int sequence) {
	}

	record StopAt(long routeStopId, int sequence, long stopId, String name, Double lat, Double lng) {
	}

	record RideRow(UUID id, String sourceMode, String status, long routeId, String routeNo, String sourceRouteId,
			String direction,
			StopAt boarding, StopAt destination, Long vehicleId, String vehicleNo, String verificationMethod,
			String verificationResult, String gpsEvidence, OffsetDateTime createdAt, OffsetDateTime expiresAt,
			OffsetDateTime boardedAt, OffsetDateTime endedAt, boolean rated) {
	}
}
