package io.github.minsdevs.jinjubus.rating;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 공개 집계 대상 평가 읽기. 공개 자격(public_eligible)·LIVE·차량 확인(CONFIRMED)·완료 Ride만 센다.
 * 기타 글(other_text)은 읽지 않는다.
 */
@Repository
class RatingReadRepository {

	private static final String PUBLIC_RATINGS = """
			FROM jinjubus.rating r
			JOIN jinjubus.ride d ON d.id = r.ride_id
			WHERE d.route_id = :route AND d.vehicle_id = :vehicle
				AND d.source_mode = 'LIVE' AND d.status = 'COMPLETED' AND d.verification_result = 'CONFIRMED'
				AND r.public_eligible
				AND r.created_at >= :since AND r.created_at <= :now
			""";

	private final JdbcClient jdbc;

	RatingReadRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<ScoredAt> publicRatings(long routeId, long vehicleId, OffsetDateTime since, OffsetDateTime now) {
		return jdbc.sql("SELECT r.score, r.created_at " + PUBLIC_RATINGS)
			.param("route", routeId).param("vehicle", vehicleId).param("since", since).param("now", now)
			.query((rs, n) -> new ScoredAt(rs.getInt("score"), rs.getObject("created_at", OffsetDateTime.class)))
			.list();
	}

	List<RatingDetail.ReasonCount> reasonCounts(long routeId, long vehicleId, OffsetDateTime since,
			OffsetDateTime now) {
		return jdbc.sql("""
				SELECT rr.code, rr.label, count(*) AS cnt
				FROM jinjubus.rating_reason_selection s
				JOIN jinjubus.rating_reason rr ON rr.code = s.reason_code
				JOIN (SELECT r.id %s) pub ON pub.id = s.rating_id
				GROUP BY rr.code, rr.label, rr.sort_order
				ORDER BY rr.sort_order, rr.code
				""".formatted(PUBLIC_RATINGS))
			.param("route", routeId).param("vehicle", vehicleId).param("since", since).param("now", now)
			.query((rs, n) -> new RatingDetail.ReasonCount(rs.getString("code"), rs.getString("label"),
					rs.getInt("cnt")))
			.list();
	}

	boolean routeAndVehicleExist(String sourceMode, long routeId, long vehicleId) {
		return jdbc.sql("""
				SELECT EXISTS (SELECT 1 FROM jinjubus.route WHERE id = :route AND source_mode = :mode)
					AND EXISTS (SELECT 1 FROM jinjubus.vehicle WHERE id = :vehicle AND source_mode = :mode)
				""").param("route", routeId).param("vehicle", vehicleId).param("mode", sourceMode)
			.query(Boolean.class)
			.single();
	}

	record ScoredAt(int score, OffsetDateTime createdAt) {
	}
}
