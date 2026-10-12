package io.github.minsdevs.jinjubus.rating;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 평가 저장. ride_id UNIQUE라 Ride당 한 건만 들어간다. 기타 글(other_text)은 비교·저장에만 쓰고 응답·로그에 내보내지 않는다.
 */
@Repository
class RatingWriteRepository {

	private final JdbcClient jdbc;

	RatingWriteRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<RatingReasonRow> activeReasons() {
		return jdbc.sql("""
				SELECT code, label, allows_text FROM jinjubus.rating_reason
				WHERE active ORDER BY sort_order, code
				""").query((rs, n) -> new RatingReasonRow(rs.getString("code"), rs.getString("label"),
						rs.getBoolean("allows_text")))
			.list();
	}

	Optional<RideForRating> findRide(UUID installationId, UUID rideId) {
		return jdbc.sql("""
				SELECT id, status, source_mode, verification_result, vehicle_id FROM jinjubus.ride
				WHERE id = :ride AND installation_id = :installation
				""").param("ride", rideId).param("installation", installationId)
			.query((rs, n) -> new RideForRating(rs.getObject("id", UUID.class), rs.getString("status"),
					rs.getString("source_mode"), rs.getString("verification_result"),
					rs.getObject("vehicle_id", Long.class)))
			.optional();
	}

	/** 처음 저장한 경우에만 id. 이미 평가가 있으면(재전송·동시 요청) 비어 있다. */
	Optional<Long> insert(UUID rideId, int score, String otherText, boolean publicEligible, String excludedReason,
			OffsetDateTime now) {
		return jdbc.sql("""
				INSERT INTO jinjubus.rating (ride_id, score, other_text, public_eligible, excluded_reason, created_at)
				VALUES (:ride, :score, :text, :eligible, :excluded, :now)
				ON CONFLICT (ride_id) DO NOTHING
				RETURNING id
				""").param("ride", rideId).param("score", score).param("text", otherText)
			.param("eligible", publicEligible).param("excluded", excludedReason).param("now", now)
			.query(Long.class).optional();
	}

	void insertReasons(long ratingId, List<String> codes) {
		for (String code : codes) {
			jdbc.sql("INSERT INTO jinjubus.rating_reason_selection (rating_id, reason_code) VALUES (:r, :c)")
				.param("r", ratingId).param("c", code).update();
		}
	}

	Optional<StoredRating> findByRide(UUID rideId) {
		return jdbc.sql("""
				SELECT r.ride_id, r.score, r.other_text, r.public_eligible, r.excluded_reason, r.created_at,
					COALESCE(array_agg(s.reason_code ORDER BY rr.sort_order, s.reason_code)
						FILTER (WHERE s.reason_code IS NOT NULL), '{}') AS reasons
				FROM jinjubus.rating r
				LEFT JOIN jinjubus.rating_reason_selection s ON s.rating_id = r.id
				LEFT JOIN jinjubus.rating_reason rr ON rr.code = s.reason_code
				WHERE r.ride_id = :ride
				GROUP BY r.id
				""").param("ride", rideId)
			.query((rs, n) -> new StoredRating(rs.getObject("ride_id", UUID.class), rs.getInt("score"),
					List.of((String[]) rs.getArray("reasons").getArray()), rs.getString("other_text"),
					rs.getBoolean("public_eligible"), rs.getString("excluded_reason"),
					rs.getObject("created_at", OffsetDateTime.class)))
			.optional();
	}

	record RatingReasonRow(String code, String label, boolean allowsText) {
	}

	record RideForRating(UUID id, String status, String sourceMode, String verificationResult, Long vehicleId) {
	}

	record StoredRating(UUID rideId, int score, List<String> reasonCodes, String otherText, boolean publicEligible,
			String excludedReason, OffsetDateTime createdAt) {
	}
}
