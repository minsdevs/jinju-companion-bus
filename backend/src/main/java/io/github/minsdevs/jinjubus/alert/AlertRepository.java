package io.github.minsdevs.jinjubus.alert;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 하차 알림 발송 기록(notification_delivery). (ride, threshold) UNIQUE라 같은 기준은 한 번만 만들어진다.
 * 푸시 토큰은 발송 직전에만 읽고 로그·기록에 남기지 않는다.
 */
@Repository
class AlertRepository {

	private final JdbcClient jdbc;

	AlertRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Optional<RideTarget> findRide(UUID rideId) {
		return jdbc.sql("SELECT id, installation_id, status FROM jinjubus.ride WHERE id = :ride")
			.param("ride", rideId)
			.query((rs, n) -> new RideTarget(rs.getObject("id", UUID.class),
					rs.getObject("installation_id", UUID.class), rs.getString("status")))
			.optional();
	}

	/** 처음 만든 경우에만 id를 돌려준다. 이미 있으면(중복·동시 요청) 비어 있다. */
	Optional<Long> claim(UUID rideId, int threshold, OffsetDateTime now) {
		return jdbc.sql("""
				INSERT INTO jinjubus.notification_delivery (ride_id, threshold, status, created_at)
				VALUES (:ride, :threshold, 'PENDING', :now)
				ON CONFLICT (ride_id, threshold) DO NOTHING
				RETURNING id
				""").param("ride", rideId).param("threshold", threshold).param("now", now)
			.query(Long.class).optional();
	}

	/** 건너뛴 기준(3→1에서 2)을 SKIPPED로 남긴다. 이미 있으면 그대로 둔다. */
	void skip(UUID rideId, int threshold, OffsetDateTime now) {
		jdbc.sql("""
				INSERT INTO jinjubus.notification_delivery (ride_id, threshold, status, created_at)
				VALUES (:ride, :threshold, 'SKIPPED', :now)
				ON CONFLICT (ride_id, threshold) DO NOTHING
				""").param("ride", rideId).param("threshold", threshold).param("now", now).update();
	}

	Optional<String> activePushToken(UUID installationId) {
		return jdbc.sql("""
				SELECT expo_push_token FROM jinjubus.push_device
				WHERE installation_id = :installation AND invalidated_at IS NULL
				""").param("installation", installationId).query(String.class).optional();
	}

	void invalidatePushToken(UUID installationId, OffsetDateTime now) {
		jdbc.sql("UPDATE jinjubus.push_device SET invalidated_at = :now WHERE installation_id = :installation")
			.param("installation", installationId).param("now", now).update();
	}

	void markSent(long deliveryId, String ticketId, OffsetDateTime now) {
		jdbc.sql("""
				UPDATE jinjubus.notification_delivery
				SET status = 'SENT', expo_ticket_id = :ticket, error_code = NULL, sent_at = :now,
					attempt_count = attempt_count + 1, last_attempt_at = :now
				WHERE id = :id
				""").param("id", deliveryId).param("ticket", ticketId).param("now", now).update();
	}

	void markFailed(long deliveryId, String errorCode, boolean countAttempt, OffsetDateTime now) {
		jdbc.sql("""
				UPDATE jinjubus.notification_delivery
				SET status = 'FAILED', error_code = :error,
					attempt_count = attempt_count + CASE WHEN :count THEN 1 ELSE 0 END,
					last_attempt_at = CASE WHEN :count THEN :now ELSE last_attempt_at END
				WHERE id = :id
				""").param("id", deliveryId).param("error", errorCode).param("count", countAttempt)
			.param("now", now).update();
	}

	void markSkipped(long deliveryId) {
		jdbc.sql("UPDATE jinjubus.notification_delivery SET status = 'SKIPPED' WHERE id = :id")
			.param("id", deliveryId).update();
	}

	/** 재시도 후보: 일시적 실패, 횟수 남음, Ride가 아직 RIDING. */
	List<Retry> retryable(List<String> retryableCodes, int maxAttempts) {
		return jdbc.sql("""
				SELECT n.id, n.ride_id, n.threshold, d.installation_id,
					EXISTS (SELECT 1 FROM jinjubus.notification_delivery x
						WHERE x.ride_id = n.ride_id AND x.threshold < n.threshold AND x.status <> 'SKIPPED') AS superseded
				FROM jinjubus.notification_delivery n
				JOIN jinjubus.ride d ON d.id = n.ride_id
				WHERE n.status = 'FAILED' AND n.error_code IN (:codes) AND n.attempt_count < :max
					AND d.status = 'RIDING'
				ORDER BY n.id
				""").param("codes", retryableCodes).param("max", maxAttempts)
			.query((rs, n) -> new Retry(rs.getLong("id"), rs.getObject("ride_id", UUID.class), rs.getInt("threshold"),
					rs.getObject("installation_id", UUID.class), rs.getBoolean("superseded")))
			.list();
	}

	/** FAILED → PENDING으로 바꾼 쪽만 재시도한다(여러 스케줄러가 같은 행을 동시에 보내지 않게). */
	boolean claimRetry(long deliveryId) {
		return jdbc.sql("UPDATE jinjubus.notification_delivery SET status = 'PENDING' WHERE id = :id AND status = 'FAILED'")
			.param("id", deliveryId).update() == 1;
	}

	record RideTarget(UUID id, UUID installationId, String status) {
	}

	record Retry(long id, UUID rideId, int threshold, UUID installationId, boolean superseded) {
	}
}
