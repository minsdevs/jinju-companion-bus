package io.github.minsdevs.jinjubus.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.zaxxer.hikari.HikariDataSource;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-65 시험 DB backup/복구와 DB 연결 끊김 회귀. 이 클래스 전용 빈 PostgreSQL(Docker)만 지우고 되살린다.
 * 운영·Supabase DB에는 접속하지 않는다. 절차와 수동 재현 결과: docs/RC_MANIFEST.md.
 * <ol>
 * <li>DEMO 흐름(설치→선택→탑승→하차→평가)으로 데이터를 만든다.</li>
 * <li>pg_dump(custom 형식)로 jinjubus 스키마를 백업하고, 스키마를 통째로 지워 데이터 손실을 흉내 낸다.</li>
 * <li>pg_restore로 되살린 뒤 표별 행 수·내용 해시가 백업 전과 같고, Flyway validate가 통과하며 추가 migration이 없는지 본다.</li>
 * <li>같은 서버·같은 토큰으로 기존 Ride·평가 중복 방지·소유권이 그대로이고 새 흐름도 되는지 확인한다.</li>
 * </ol>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "spring.flyway.locations=classpath:db/migration,classpath:db/demo",
				"jinjubus.data.source-mode=DEMO" })
@Import(TestcontainersConfiguration.class)
class BackupRestoreTests {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final String DUMP = "/tmp/min65-jinjubus.dump";

	@LocalServerPort
	private int port;

	@Autowired
	private PostgreSQLContainer postgres;

	@Autowired
	private HikariDataSource dataSource;

	@Autowired
	private Flyway flyway;

	@Autowired
	private JdbcClient jdbc;

	private final HttpClient http = HttpClient.newHttpClient();

	@BeforeEach
	void freshConnections() {
		// 앞 테스트에서 끊은 연결이 풀에 남지 않게 한다.
		evictConnections();
	}

	@Test
	void dumpDropAndRestoreKeepsDataAndApiBehaviour() throws Exception {
		String token = register();
		String ride = completedRideWithRating(token, 4);
		String otherToken = register();
		completedRideWithRating(otherToken, 2);
		Map<String, String> before = tableDigests();
		assertThat(before).containsKeys("installation", "ride", "rating", "flyway_schema_history");

		exec("pg_dump", "-U", postgres.getUsername(), "-d", postgres.getDatabaseName(), "-Fc", "--schema=jinjubus",
				"-f", DUMP);
		// 데이터 손실을 흉내 낸다. 이 테스트 전용 컨테이너의 시험 DB다.
		exec("psql", "-U", postgres.getUsername(), "-d", postgres.getDatabaseName(), "-v", "ON_ERROR_STOP=1", "-c",
				"DROP SCHEMA jinjubus CASCADE");
		evictConnections();
		assertThat(status(token, "GET", "/api/v1/rides/" + ride, null)).as("스키마가 없으면 정상 응답이 아니다")
			.isGreaterThanOrEqualTo(500);

		exec("pg_restore", "-U", postgres.getUsername(), "-d", postgres.getDatabaseName(), "--exit-on-error", DUMP);
		evictConnections();

		assertThat(tableDigests()).isEqualTo(before);
		flyway.validate();
		assertThat(flyway.migrate().migrationsExecuted).isZero();
		Integer rlsOff = jdbc.sql("""
				SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
				WHERE n.nspname = 'jinjubus' AND c.relkind = 'r' AND NOT c.relrowsecurity""")
			.query(Integer.class).single();
		assertThat(rlsOff).as("복구 뒤에도 모든 표의 RLS가 켜져 있다").isZero();

		JsonNode restored = get(token, "/api/v1/rides/" + ride);
		assertThat(restored.get("status").asString()).isEqualTo("COMPLETED");
		assertThat(restored.at("/rating/submitted").asBoolean()).isTrue();
		assertThat(status(token, "POST", "/api/v1/rides/" + ride + "/rating", rating(4))).as("같은 내용 재전송")
			.isEqualTo(200);
		assertThat(status(token, "POST", "/api/v1/rides/" + ride + "/rating", rating(1))).as("다른 내용").isEqualTo(409);
		assertThat(status(otherToken, "GET", "/api/v1/rides/" + ride, null)).as("다른 설치").isEqualTo(404);
		completedRideWithRating(register(), 5);
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.rating WHERE ride_id = :r::uuid").param("r", ride)
			.query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void droppedDatabaseConnectionsRecoverWithoutDuplicates() throws Exception {
		String token = register();
		String ride = createRide(token, UUID.randomUUID().toString());
		send(token, "POST", "/api/v1/rides/" + ride + "/board", "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}",
				200);

		// 서버가 잡고 있는 DB 연결을 DB 쪽에서 모두 끊는다(재시작·네트워크 끊김과 같은 상태).
		exec("psql", "-U", postgres.getUsername(), "-d", postgres.getDatabaseName(), "-c", """
				SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity
				WHERE datname = current_database() AND pid <> pg_backend_pid() AND backend_type = 'client backend'""");

		// 끊긴 연결을 처음 꺼낸 요청은 500으로 실패할 수 있다(HikariCP는 0.5초 안에 쓴 연결을 다시 검사하지 않는다).
		// 실패한 요청은 DB에 반영되지 않고, 끊긴 연결이 버려지면 같은 요청이 정상 처리된다(풀 최대 10개).
		int failures = 0;
		while (status(token, "GET", "/api/v1/rides/active", null) != 200) {
			failures++;
			assertThat(failures).as("끊긴 연결 수(풀 크기) 안에서 회복").isLessThanOrEqualTo(10);
		}
		System.out.printf("MIN-65 dropped connections: failedRequestsBeforeRecovery=%d%n", failures);
		assertThat(jdbc.sql("SELECT status FROM jinjubus.ride WHERE id = :r::uuid").param("r", ride)
			.query(String.class).single()).isEqualTo("RIDING");
		assertThat(get(token, "/api/v1/rides/active").at("/ride/rideId").asString()).isEqualTo(ride);
		send(token, "POST", "/api/v1/rides/" + ride + "/complete", "", 200);
		send(token, "POST", "/api/v1/rides/" + ride + "/complete", "", 200);
		assertThat(status(token, "POST", "/api/v1/rides/" + ride + "/rating", rating(3))).isEqualTo(201);
		assertThat(status(token, "POST", "/api/v1/rides/" + ride + "/rating", rating(3))).isEqualTo(200);
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.rating WHERE ride_id = :r::uuid").param("r", ride)
			.query(Integer.class).single()).isEqualTo(1);
	}

	// 도움 함수 -------------------------------------------------------------------------

	/** 풀의 기존 연결을 버리고 다음 요청부터 새 연결을 쓴다(풀이 아직 시작 전이면 할 일이 없다). */
	private void evictConnections() {
		var pool = dataSource.getHikariPoolMXBean();
		if (pool != null) {
			pool.softEvictConnections();
		}
	}

	/** 표 이름 → "행 수:내용 md5". 행을 텍스트로 정렬해 순서와 무관하게 비교한다. */
	private Map<String, String> tableDigests() {
		List<String> tables = jdbc.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'jinjubus' ORDER BY 1")
			.query(String.class).list();
		Map<String, String> digests = new LinkedHashMap<>();
		for (String table : tables) {
			digests.put(table, jdbc.sql("SELECT count(*) || ':' || coalesce(md5(string_agg(x::text, '|' ORDER BY x::text)), '-') "
					+ "FROM jinjubus." + table + " x").query(String.class).single());
		}
		return digests;
	}

	private void exec(String... command) throws Exception {
		ExecResult result = postgres.execInContainer(command);
		assertThat(result.getExitCode()).as(String.join(" ", command) + "\n" + result.getStderr()).isZero();
	}

	private String completedRideWithRating(String token, int score) throws Exception {
		String ride = createRide(token, UUID.randomUUID().toString());
		send(token, "POST", "/api/v1/rides/" + ride + "/board", "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}",
				200);
		send(token, "POST", "/api/v1/rides/" + ride + "/complete", "", 200);
		assertThat(status(token, "POST", "/api/v1/rides/" + ride + "/rating", rating(score))).isEqualTo(201);
		return ride;
	}

	/** 시연100 방향 0: 시연 대학 앞(순서 1) → 시연 역(순서 3). */
	private String createRide(String token, String key) throws Exception {
		long boarding = routeStop(1);
		long destination = routeStop(3);
		HttpResponse<String> response = http.send(request(token, "/api/v1/rides")
			.header("Content-Type", "application/json").header("Idempotency-Key", key)
			.POST(HttpRequest.BodyPublishers.ofString("{\"boardingRouteStopId\":\"" + boarding
					+ "\",\"destinationRouteStopId\":\"" + destination + "\",\"candidateVehicleId\":null}"))
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return JSON.readTree(response.body()).get("rideId").asString();
	}

	private long routeStop(int sequence) {
		return jdbc.sql("""
				SELECT rs.id FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_mode = 'DEMO' AND r.source_route_id = 'DEMO-R1' AND rs.direction = '0'
				  AND rs.stop_sequence = :s""").param("s", sequence).query(Long.class).single();
	}

	private static String rating(int score) {
		return score == 5 ? "{\"score\":5,\"reasonCodes\":[],\"otherText\":null}"
				: "{\"score\":" + score + ",\"reasonCodes\":[\"OTHER\"],\"otherText\":\"MIN-65 시험\"}";
	}

	private String register() throws Exception {
		HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/api/v1/installations"))
			.POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).isEqualTo(201);
		return JSON.readTree(response.body()).get("token").asString();
	}

	private JsonNode get(String token, String path) throws Exception {
		HttpResponse<String> response = http.send(request(token, path).GET().build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return JSON.readTree(response.body());
	}

	private void send(String token, String method, String path, String body, int expected) throws Exception {
		assertThat(status(token, method, path, body)).isEqualTo(expected);
	}

	private int status(String token, String method, String path, String body) throws Exception {
		HttpRequest.Builder request = request(token, path);
		if (body == null) {
			request.GET();
		}
		else {
			request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
		}
		return http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
	}

	private HttpRequest.Builder request(String token, String path) {
		return HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token);
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}
}
