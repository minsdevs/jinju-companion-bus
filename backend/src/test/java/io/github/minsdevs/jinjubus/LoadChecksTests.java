package io.github.minsdevs.jinjubus;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-61 동시 사용·중복 제출·캐시 공유·응답 시간(10/22). 실제 HTTP(임의 포트 서버) + 빈 PostgreSQL(Docker) + MIN-44 seed.
 * 진주 원천은 로컬 stub(저장된 35005 실제 공개 응답, 응답 지연 200ms)이며 공공 API는 부르지 않는다.
 * 도착 결과 재사용 TTL 5초는 이 측정 전용 값이다(운영 TTL은 MIN-43 미정). 측정값은 이 PC·이 조건의 결과이며
 * 실제 공공 API 지연이나 운영 서버 성능을 보장하지 않는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "jinjubus.data.source-mode=LIVE", "jinjubus.source.jinju.service-key=test-key",
				"jinjubus.source.jinju.request-timeout=PT2S", "jinjubus.data.arrival-cache-ttl=PT5S" })
@Import(TestcontainersConfiguration.class)
class LoadChecksTests {

	private static final Path SEED = Path.of("..", "data", "seeds", "min44", "upsert-static.sql");

	private static final long UPSTREAM_DELAY_MILLIS = 200;

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final AtomicInteger UPSTREAM_CALLS = new AtomicInteger();

	private static final HttpServer UPSTREAM;

	private static final String RECORDED;

	static {
		try {
			RECORDED = JSON.writeValueAsString(
					JSON.readTree(Path.of("..", "data", "fixtures", "min39-jinju-arrival-35005.json").toFile())
						.get("response"));
			UPSTREAM = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		UPSTREAM.setExecutor(Executors.newCachedThreadPool());
		UPSTREAM.createContext("/getBstaArrival", exchange -> {
			UPSTREAM_CALLS.incrementAndGet();
			try {
				Thread.sleep(UPSTREAM_DELAY_MILLIS);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
			byte[] body = RECORDED.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		});
		UPSTREAM.start();
	}

	@LocalServerPort
	private int port;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcClient jdbc;

	private final HttpClient http = HttpClient.newHttpClient();

	@DynamicPropertySource
	static void upstream(DynamicPropertyRegistry registry) {
		registry.add("jinjubus.source.jinju.base-url", () -> "http://127.0.0.1:" + UPSTREAM.getAddress().getPort());
	}

	@AfterAll
	static void stopUpstream() {
		UPSTREAM.stop(0);
	}

	@BeforeEach
	void seed() throws Exception {
		try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
			statement.execute(Files.readString(SEED, StandardCharsets.UTF_8));
		}
	}

	@Test
	void fourUsersRunTheWholeFlowAtOnceWithoutMixingData() throws Exception {
		long stop = stop("35005");
		long destination = occurrence(30);
		List<Callable<String>> users = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			users.add(() -> {
				String token = register();
				JsonNode arrival = get(token, "/api/v1/stops/" + stop + "/arrivals").at("/arrivals/0");
				String ride = send(token, "POST", "/api/v1/rides", "{\"boardingRouteStopId\":\""
						+ arrival.get("boardingRouteStopId").asString() + "\",\"destinationRouteStopId\":\"" + destination
						+ "\",\"candidateVehicleId\":null}", 201).get("rideId").asString();
				send(token, "POST", "/api/v1/rides/" + ride + "/board",
						"{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}", 200);
				send(token, "POST", "/api/v1/rides/" + ride + "/complete", "", 200);
				send(token, "POST", "/api/v1/rides/" + ride + "/rating",
						"{\"score\":5,\"reasonCodes\":[],\"otherText\":null}", 201);
				assertThat(get(token, "/api/v1/rides/" + ride).at("/rating/submitted").asBoolean()).isTrue();
				return ride;
			});
		}
		List<String> rides = runAll(users);

		assertThat(rides).doesNotHaveDuplicates().hasSize(4);
		assertThat(jdbc.sql("SELECT count(DISTINCT installation_id) FROM jinjubus.ride WHERE id IN (:ids)")
			.param("ids", rides.stream().map(UUID::fromString).toList()).query(Integer.class).single()).isEqualTo(4);
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.rating WHERE ride_id IN (:ids)")
			.param("ids", rides.stream().map(UUID::fromString).toList()).query(Integer.class).single()).isEqualTo(4);
	}

	@Test
	void duplicateSubmissionsAtOnceStoreOneRideAndOneRating() throws Exception {
		String token = register();
		long boarding = occurrence(26);
		String key = UUID.randomUUID().toString();
		String body = "{\"boardingRouteStopId\":\"" + boarding + "\",\"destinationRouteStopId\":\"" + occurrence(30)
				+ "\",\"candidateVehicleId\":null}";
		List<Callable<Integer>> creates = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			creates.add(() -> status(token, "POST", "/api/v1/rides", body, key));
		}
		List<Integer> statuses = runAll(creates);
		assertThat(statuses).containsOnly(200, 201).containsOnlyOnce(201);
		String ride = jdbc.sql("SELECT r.id::text FROM jinjubus.ride r JOIN jinjubus.installation i ON i.id = r.installation_id "
				+ "WHERE r.create_idempotency_key = :k").param("k", UUID.fromString(key)).query(String.class).single();

		send(token, "POST", "/api/v1/rides/" + ride + "/board", "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}",
				200);
		send(token, "POST", "/api/v1/rides/" + ride + "/complete", "", 200);
		List<Callable<Integer>> ratings = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			ratings.add(() -> status(token, "POST", "/api/v1/rides/" + ride + "/rating",
					"{\"score\":5,\"reasonCodes\":[],\"otherText\":null}", null));
		}
		assertThat(runAll(ratings)).containsOnly(200, 201).containsOnlyOnce(201);
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.rating WHERE ride_id = :r::uuid").param("r", ride)
			.query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void cachedArrivalsMeetInternalP95TargetAndShareUpstreamCalls() throws Exception {
		// 다른 테스트가 쓰지 않은 정류장이라 첫 조회는 캐시 미스(원천 200ms)이며 측정에 포함된다.
		long stop = stop("35006");
		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			tokens.add(register());
		}
		UPSTREAM_CALLS.set(0);
		List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
		List<Callable<Integer>> clients = new ArrayList<>();
		for (String token : tokens) {
			clients.add(() -> {
				int ok = 0;
				for (int i = 0; i < 50; i++) {
					long started = System.nanoTime();
					int status = status(token, "GET", "/api/v1/stops/" + stop + "/arrivals", null, null);
					latencies.add((System.nanoTime() - started) / 1_000_000);
					ok += status == 200 ? 1 : 0;
				}
				return ok;
			});
		}
		long wallStart = System.nanoTime();
		List<Integer> ok = runAll(clients);
		long wallMillis = (System.nanoTime() - wallStart) / 1_000_000;

		List<Long> sorted = new ArrayList<>(latencies);
		Collections.sort(sorted);
		long p50 = sorted.get((int) Math.ceil(sorted.size() * 0.50) - 1);
		long p95 = sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
		long max = sorted.get(sorted.size() - 1);
		System.out.printf("MIN-61 load: requests=%d clients=4 ok=%d upstreamCalls=%d upstreamDelayMs=%d ttl=PT5S "
				+ "p50Ms=%d p95Ms=%d maxMs=%d wallMs=%d%n", sorted.size(), ok.stream().mapToInt(Integer::intValue).sum(),
				UPSTREAM_CALLS.get(), UPSTREAM_DELAY_MILLIS, p50, p95, max, wallMillis);

		assertThat(ok).containsOnly(50);
		assertThat(UPSTREAM_CALLS.get()).as("200회 조회를 원천 몇 번으로 묶었는지").isBetween(1, 9);
		assertThat(p95).as("내부 목표 p95 500ms(이 조건)").isLessThan(500);
	}

	// 도움 함수 -------------------------------------------------------------------------

	private static <T> List<T> runAll(List<Callable<T>> tasks) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
		try {
			List<T> results = new ArrayList<>();
			for (Future<T> future : pool.invokeAll(tasks)) {
				results.add(future.get(60, TimeUnit.SECONDS));
			}
			return results;
		}
		finally {
			pool.shutdownNow();
		}
	}

	private String register() throws Exception {
		HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/api/v1/installations"))
			.POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).isEqualTo(201);
		return JSON.readTree(response.body()).get("token").asString();
	}

	private JsonNode get(String token, String path) throws Exception {
		HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri(path))
			.header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return JSON.readTree(response.body());
	}

	private JsonNode send(String token, String method, String path, String body, int expected) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token)
			.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
		if (path.equals("/api/v1/rides")) {
			request.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).as(response.body()).isEqualTo(expected);
		return JSON.readTree(response.body());
	}

	private int status(String token, String method, String path, String body, String idempotencyKey)
			throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token);
		if (body == null) {
			request.GET();
		}
		else {
			request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
		}
		if (idempotencyKey != null) {
			request.header("Idempotency-Key", idempotencyKey);
		}
		return http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private long stop(String bstaSrvcId) {
		return jdbc.sql("SELECT id FROM jinjubus.stop WHERE source_mode = 'LIVE' AND source_stop_id = :id")
			.param("id", "JINJU:stop:" + bstaSrvcId).query(Long.class).single();
	}

	/** 120/0 방향 2의 순서 sequence. 26 = 진주시청(35005). */
	private long occurrence(int sequence) {
		return jdbc.sql("""
				SELECT rs.id FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_mode = 'LIVE' AND r.source_route_id = 'JINJU:route:120:0' AND rs.direction = '2'
				  AND rs.stop_sequence = :s""").param("s", sequence).query(Long.class).single();
	}
}
