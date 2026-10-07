package io.github.minsdevs.jinjubus.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;

/**
 * 빈 DB에 V1 migration을 적용한 뒤 제약·권한을 확인한다. 각 테스트는 롤백된다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class SchemaMigrationTests {

	static final List<String> TABLES = List.of("installation", "route", "stop", "route_stop", "vehicle",
			"ride", "rating_reason", "rating", "rating_reason_selection", "push_device", "notification_delivery");

	@Autowired
	private JdbcClient jdbc;

	private UUID installationId;

	private long routeId;

	private long vehicleId;

	/** 노선 12(방향 0): 1=A, 2=B, 3=A(같은 정류장 재방문). */
	private long[] routeStops;

	@BeforeEach
	void seed() {
		installationId = installation();
		long stopA = insertReturningId("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('DEMO', 'S-A', 'A') RETURNING id");
		long stopB = insertReturningId("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('DEMO', 'S-B', 'B') RETURNING id");
		routeId = insertReturningId("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('DEMO', 'R-12', '12') RETURNING id");
		routeStops = new long[] { routeStop(routeId, "0", 1, stopA), routeStop(routeId, "0", 2, stopB),
				routeStop(routeId, "0", 3, stopA) };
		vehicleId = insertReturningId("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('DEMO', 'DEMO-1') RETURNING id");
	}

	@Test
	void dataApiRolesHaveNoAccessAndRlsIsOn() {
		// 시험 DB가 "새 객체 권한 자동 부여" 상태였는지 먼저 확인한다(supabase-like-roles.sql).
		Integer defaultAcls = jdbc.sql("SELECT count(*) FROM pg_default_acl").query(Integer.class).single();
		assertThat(defaultAcls).isPositive();

		for (String role : List.of("anon", "authenticated")) {
			Boolean schemaUsage = jdbc.sql("SELECT has_schema_privilege(:role, 'jinjubus', 'USAGE')")
				.param("role", role)
				.query(Boolean.class)
				.single();
			assertThat(schemaUsage).as("%s schema usage", role).isFalse();
			for (String table : TABLES) {
				Boolean any = jdbc.sql("""
						SELECT has_table_privilege(:role, :table, 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER')
						""").param("role", role).param("table", "jinjubus." + table).query(Boolean.class).single();
				assertThat(any).as("%s on %s", role, table).isFalse();
			}
		}

		List<String> withoutRls = jdbc.sql("""
				SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
				WHERE n.nspname = 'jinjubus' AND c.relkind = 'r' AND NOT c.relrowsecurity
				""").query(String.class).list();
		assertThat(withoutRls).isEmpty();
	}

	@Test
	void sameStopTwiceOnRouteIsAllowedButSequenceIsUnique() {
		Integer occurrences = jdbc.sql("""
				SELECT count(*) FROM jinjubus.route_stop
				WHERE route_id = :route AND stop_id = (SELECT stop_id FROM jinjubus.route_stop WHERE id = :first)
				""").param("route", routeId).param("first", routeStops[0]).query(Integer.class).single();
		assertThat(occurrences).isEqualTo(2);

		long stopId = jdbc.sql("SELECT stop_id FROM jinjubus.route_stop WHERE id = :id")
			.param("id", routeStops[1])
			.query(Long.class)
			.single();
		assertThatThrownBy(() -> routeStop(routeId, "0", 2, stopId)).isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	void rideRejectsUnknownInstallation() {
		assertThatThrownBy(() -> ride(UUID.randomUUID(), routeStops[0], routeStops[1], "SELECTED"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void rideRejectsStopFromAnotherRoute() {
		long otherRoute = insertReturningId("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('DEMO', 'R-34', '34') RETURNING id");
		long stopId = jdbc.sql("SELECT stop_id FROM jinjubus.route_stop WHERE id = :id")
			.param("id", routeStops[1])
			.query(Long.class)
			.single();
		long foreign = routeStop(otherRoute, "0", 1, stopId);

		assertThatThrownBy(() -> ride(installationId, routeStops[0], foreign, "SELECTED"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void onlyOneActiveRidePerInstallation() {
		ride(installationId, routeStops[0], routeStops[1], "SELECTED");

		assertThatThrownBy(() -> ride(installationId, routeStops[0], routeStops[2], "SELECTED"))
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	void newRideAllowedAfterPreviousEnds() {
		UUID first = ride(installationId, routeStops[0], routeStops[1], "SELECTED");
		jdbc.sql("UPDATE jinjubus.ride SET status = 'CANCELLED', ended_at = now() WHERE id = :id")
			.param("id", first)
			.update();

		assertThat(ride(installationId, routeStops[0], routeStops[2], "SELECTED")).isNotEqualTo(first);
	}

	@Test
	void completedRideMustHaveBoardedAt() {
		assertThatThrownBy(() -> jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, status, ended_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), 'DEMO', :route, '0', :b, :d, 'COMPLETED', now())
				""").param("inst", installationId).param("route", routeId).param("b", routeStops[0])
			.param("d", routeStops[1]).update()).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void ratingIsOncePerRide() {
		UUID ride = ride(installationId, routeStops[0], routeStops[1], "COMPLETED");
		rating(ride, 5, null);

		assertThatThrownBy(() -> rating(ride, 4, null)).isInstanceOf(DuplicateKeyException.class);
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 6 })
	void ratingScoreMustBeOneToFive(int score) {
		UUID ride = ride(installationId, routeStops[0], routeStops[1], "COMPLETED");

		assertThatThrownBy(() -> rating(ride, score, null)).isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "   ", "줄바꿈\n금지", "가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바" })
	void otherTextMustBeShortSingleLine(String text) {
		UUID ride = ride(installationId, routeStops[0], routeStops[1], "COMPLETED");

		assertThatThrownBy(() -> rating(ride, 2, text)).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void ratingReasonSelectionRequiresKnownReason() {
		UUID ride = ride(installationId, routeStops[0], routeStops[1], "COMPLETED");
		long rating = rating(ride, 2, "기타 의견");
		jdbc.sql("INSERT INTO jinjubus.rating_reason_selection (rating_id, reason_code) VALUES (:r, 'OTHER')")
			.param("r", rating)
			.update();

		assertThatThrownBy(() -> jdbc
			.sql("INSERT INTO jinjubus.rating_reason_selection (rating_id, reason_code) VALUES (:r, 'NOPE')")
			.param("r", rating)
			.update()).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void stopAlertIsOncePerThreshold() {
		UUID ride = ride(installationId, routeStops[0], routeStops[2], "RIDING");
		String insert = "INSERT INTO jinjubus.notification_delivery (ride_id, threshold, status) VALUES (:ride, 2, 'PENDING')";
		jdbc.sql(insert).param("ride", ride).update();

		assertThatThrownBy(() -> jdbc.sql(insert).param("ride", ride).update())
			.isInstanceOf(DuplicateKeyException.class);
	}

	private UUID installation() {
		return jdbc.sql("INSERT INTO jinjubus.installation (token_hash) VALUES (sha256(gen_random_uuid()::text::bytea)) RETURNING id")
			.query(UUID.class)
			.single();
	}

	private long routeStop(long route, String direction, int sequence, long stop) {
		return jdbc.sql("""
				INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id)
				VALUES (:route, :direction, :sequence, :stop) RETURNING id
				""").param("route", route).param("direction", direction).param("sequence", sequence)
			.param("stop", stop).query(Long.class).single();
	}

	private UUID ride(UUID installation, long boarding, long destination, String status) {
		boolean boarded = !status.equals("SELECTED");
		boolean ended = status.equals("COMPLETED");
		return jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, vehicle_id, status,
					boarded_at, ended_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), 'DEMO', :route, '0', :b, :d, :vehicle, :status,
					CASE WHEN :boarded THEN now() END, CASE WHEN :ended THEN now() END)
				RETURNING id
				""").param("inst", installation).param("route", routeId).param("b", boarding).param("d", destination)
			.param("vehicle", vehicleId).param("status", status).param("boarded", boarded).param("ended", ended)
			.query(UUID.class).single();
	}

	private long rating(UUID ride, int score, String otherText) {
		return jdbc.sql("""
				INSERT INTO jinjubus.rating (ride_id, score, other_text, public_eligible, excluded_reason)
				VALUES (:ride, :score, :text, false, 'DEMO_DATA') RETURNING id
				""").param("ride", ride).param("score", score).param("text", otherText).query(Long.class).single();
	}

	private long insertReturningId(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}
}
