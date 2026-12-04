package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.sun.net.httpserver.HttpServer;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-57 · LIVE 원천 → 정규화 → 후보 → 탑승 → 평가 자격을 실제 서버 요청·응답으로 연결한다.
 * DB는 빈 PostgreSQL + migration + Data MIN-44 정적 seed(110/0·120/0). 진주 원천은 로컬 HTTP 서버가 Data가 저장한
 * 실제 공개 응답(data/fixtures, 키 제거본)을 그대로 돌려준다. 공공 API는 호출하지 않으며, 이 시험은 고정자료 재생이지
 * 실제 LIVE 성공이 아니다. 진주남중 130/132 재생에 필요한 정류장·노선만 시험용 LIVE 행으로 더 넣는다.
 */
@SpringBootTest(properties = { "jinjubus.data.source-mode=LIVE", "jinjubus.source.jinju.service-key=test-key",
		"jinjubus.source.jinju.request-timeout=PT0.5S" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LiveSourceApiTests {

	private static final Path SEED = Path.of("..", "data", "seeds", "min44", "upsert-static.sql");

	private static final Path FIXTURES = Path.of("..", "data", "fixtures");

	private static final String ROUTE_120 = "JINJU:route:120:0";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final HttpServer SOURCE;

	private static final AtomicInteger REQUESTS = new AtomicInteger();

	/** 정류소 ID → 다음 응답들(마지막 응답은 계속 반복). */
	private static final Map<String, List<Reply>> REPLIES = new HashMap<>();

	private static OpenApiDocument contract;

	private static String seedSql;

	static {
		try {
			SOURCE = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		SOURCE.setExecutor(Executors.newCachedThreadPool());
		SOURCE.createContext("/getBstaArrival", exchange -> {
			REQUESTS.incrementAndGet();
			String stop = exchange.getRequestURI().getRawQuery().replaceAll(".*bstaSrvcId=(\\d+).*", "$1");
			Reply reply = next(stop);
			if (reply.delayMillis() > 0) {
				try {
					Thread.sleep(reply.delayMillis());
				}
				catch (InterruptedException ex) {
					Thread.currentThread().interrupt();
				}
			}
			byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
			if (reply.retryAfter() != null) {
				exchange.getResponseHeaders().add("Retry-After", reply.retryAfter());
			}
			try (OutputStream out = exchange.getResponseBody()) {
				exchange.sendResponseHeaders(reply.status(), body.length);
				out.write(body);
			}
			catch (IOException ex) {
				// 시간 초과 시험에서는 서버가 먼저 끊는다.
			}
		});
		SOURCE.start();
	}

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private DataSource dataSource;

	private String token;

	@DynamicPropertySource
	static void source(DynamicPropertyRegistry registry) {
		registry.add("jinjubus.source.jinju.base-url", () -> "http://127.0.0.1:" + SOURCE.getAddress().getPort());
	}

	@BeforeAll
	static void load() throws Exception {
		contract = OpenApiDocument.load();
		seedSql = Files.readString(SEED, StandardCharsets.UTF_8);
	}

	@AfterAll
	static void stop() {
		SOURCE.stop(0);
	}

	@BeforeEach
	void seed() throws Exception {
		try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
			statement.execute(seedSql);
		}
		synchronized (REPLIES) {
			REPLIES.clear();
		}
		REQUESTS.set(0);
		token = register();
	}

	// 정상 흐름 -------------------------------------------------------------------------

	@Test
	void recordedArrivalBecomesSupportedUncertainCandidate() throws Exception {
		reply("35005", ok("min39-jinju-arrival-35005.json"));

		JsonNode body = ok("/api/v1/stops/" + stop("35005") + "/arrivals", "StopArrivals");

		assertThat(body.at("/meta/sourceMode").asString()).isEqualTo("LIVE");
		assertThat(body.at("/meta/freshnessState").asString()).as("관측 시각 미확인").isEqualTo("UNKNOWN");
		assertThat(body.at("/meta/observedAt").asString()).as("timestamp(응답일시)를 관측 시각으로 옮김")
			.isEqualTo("2026-10-07T17:17:07+09:00");
		assertThat(body.at("/meta/fetchedAt").isNull()).isFalse();
		assertThat(texts(body.at("/meta/notices"))).as("vhno가 있으면 차량 미확인 알림이 없다").isEmpty();
		// 원본 18행 중 seed에 있는 노선(120/0)만 남는다. 미지원 노선의 routeId를 만들지 않는다.
		JsonNode arrivals = body.get("arrivals");
		assertThat(arrivals).hasSize(1);
		JsonNode a = arrivals.get(0);
		assertThat(a.get("routeNo").asString()).isEqualTo("120");
		assertThat(a.at("/direction/code").asString()).as("정적 seed에서 120은 35005를 방향 2로 한 번만 지남")
			.isEqualTo("2");
		assertThat(a.get("boardingRouteStopId").asString()).isEqualTo(s(occurrence(ROUTE_120, "2", 26)));
		assertThat(a.get("etaSeconds").asInt()).as("resdlTime을 초로 옮김").isEqualTo(228);
		assertThat(a.get("remainingStops").asInt()).isEqualTo(3);
		// 원천 차량번호(vhno)가 있으면 그 차량으로 확정한다(사용자 결정). 평점 요약도 함께 내려간다.
		assertThat(a.at("/vehicle/vehicleNo").asString()).isEqualTo("5447");
		assertThat(a.get("vehicleMatch").asString()).isEqualTo("CONFIRMED");
		assertThat(a.at("/ratingSummary/displayState").asString()).as("아직 평가가 없는 시험 DB").isEqualTo("NO_RATINGS");
	}

	@Test
	void liveRideRunsToRatingButStaysOutOfPublicScore() throws Exception {
		reply("35005", ok("min39-jinju-arrival-35005.json"));
		JsonNode arrival = ok("/api/v1/stops/" + stop("35005") + "/arrivals", "StopArrivals").at("/arrivals/0");

		String rideId = created(arrival.get("boardingRouteStopId").asString(), s(occurrence(ROUTE_120, "2", 30)),
				null);
		JsonNode boarded = ride(post("/api/v1/rides/" + rideId + "/board").contentType(MediaType.APPLICATION_JSON)
			.content("{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}"));
		assertThat(boarded.get("status").asString()).isEqualTo("RIDING");
		assertThat(boarded.at("/verification/result").asString()).as("사용자 확인만으로 차량 확정 안 함")
			.isEqualTo("UNCERTAIN");
		assertThat(boarded.get("progress").isNull()).as("LIVE 진행 정보는 원천 한계로 만들지 않음").isTrue();

		JsonNode completed = ride(post("/api/v1/rides/" + rideId + "/complete"));
		assertThat(completed.get("status").asString()).isEqualTo("COMPLETED");
		assertThat(completed.at("/rating/canSubmit").asBoolean()).isTrue();
		assertThat(completed.at("/rating/publicEligible").asBoolean()).isFalse();

		MvcResult rating = perform(post("/api/v1/rides/" + rideId + "/rating").contentType(MediaType.APPLICATION_JSON)
			.content("{\"score\":5,\"reasonCodes\":[],\"otherText\":null}"));
		assertThat(rating.getResponse().getStatus()).as(rating.getResponse().getContentAsString()).isEqualTo(201);
		JsonNode after = ok("/api/v1/rides/" + rideId, "Ride");
		assertThat(after.at("/rating/submitted").asBoolean()).isTrue();
		assertThat(after.at("/rating/publicEligible").asBoolean()).isFalse();
		assertThat(jdbc.sql("SELECT public_eligible FROM jinjubus.rating WHERE ride_id = :r").param("r",
				UUID.fromString(rideId)).query(Boolean.class).single()).isFalse();
	}

	@Test
	void sameVehicleNumberConfirmsEachRouteItAppearsOn() throws Exception {
		long vehicle = vehicle("5447");
		reply("35005", ok("min39-jinju-arrival-35005.json"));

		JsonNode arrival = ok("/api/v1/stops/" + stop("35005") + "/arrivals", "StopArrivals").at("/arrivals/0");
		assertThat(arrival.at("/vehicle/vehicleId").asString()).isEqualTo(s(vehicle));
		assertThat(arrival.get("vehicleMatch").asString()).as("vhno가 같으면 확정").isEqualTo("CONFIRMED");
		assertThat(arrival.at("/ratingSummary/displayState").asString()).isEqualTo("NO_RATINGS");

		String rideId = created(arrival.get("boardingRouteStopId").asString(), s(occurrence(ROUTE_120, "2", 30)),
				s(vehicle));
		assertThat(ok("/api/v1/rides/" + rideId, "Ride").at("/vehicle/vehicleNo").asString())
			.as("확정 후보면 앱이 보낸 차량을 저장함").isEqualTo("5447");
		perform(post("/api/v1/rides/" + rideId + "/cancel"));
	}

	@Test
	void recordedNearbyTwoCandidatesEachConfirmByVehicleNumber() throws Exception {
		// 진주남중학교 20013: 130/5422 뒤·132/5661 앞(MIN-48). 시험용으로 두 노선의 해당 정류장만 넣는다.
		long namjung = id("""
				INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'JINJU:stop:20013', '진주남중학교')
				ON CONFLICT (source_mode, source_stop_id) DO UPDATE SET name = EXCLUDED.name RETURNING id""");
		long next = id("""
				INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'JINJU:stop:T-NEXT', '시험 다음')
				ON CONFLICT (source_mode, source_stop_id) DO UPDATE SET name = EXCLUDED.name RETURNING id""");
		for (String routeNo : List.of("130", "132")) {
			long route = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'JINJU:route:"
					+ routeNo + ":0', '" + routeNo + "') ON CONFLICT (source_mode, source_route_id) DO UPDATE SET route_no = EXCLUDED.route_no RETURNING id");
			jdbc.sql("""
					INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id)
					VALUES (:r, '1', 1, :a), (:r, '1', 2, :b) ON CONFLICT DO NOTHING""").param("r", route)
				.param("a", namjung).param("b", next).update();
		}
		long v5422 = vehicle("5422");
		vehicle("5661");
		reply("20013", ok("min48-20261017-172143-namjung/008-arrival-20013.json"));

		JsonNode arrivals = ok("/api/v1/stops/" + namjung + "/arrivals", "StopArrivals").get("arrivals");

		assertThat(texts(arrivals, "routeNo")).containsExactlyInAnyOrder("130", "132");
		for (JsonNode a : arrivals) {
			assertThat(a.get("vehicleMatch").asString()).as("vhno가 있으면 확정").isEqualTo("CONFIRMED");
			assertThat(a.get("ratingSummary").isNull()).isFalse();
		}
		JsonNode a130 = arrivals.get(texts(arrivals, "routeNo").indexOf("130"));
		String rideId = created(a130.get("boardingRouteStopId").asString(),
				s(jdbc.sql("SELECT rs.id FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id "
						+ "WHERE r.source_route_id = 'JINJU:route:130:0' AND rs.stop_sequence = 2").query(Long.class).single()),
				s(v5422));
		JsonNode ride = ok("/api/v1/rides/" + rideId, "Ride");
		assertThat(ride.at("/vehicle/vehicleNo").asString()).as("확정된 차량을 저장").isEqualTo("5422");
		assertThat(ride.at("/route/routeNo").asString()).isEqualTo("130");
		perform(post("/api/v1/rides/" + rideId + "/cancel"));
	}

	// 원천 누락·지연·복구 ---------------------------------------------------------------

	@Test
	void missingDelayedAndRecoveredSourceKeepsTheRide() throws Exception {
		String noData = body("min56-20261015-preflight/probe-check/001-location-130-1.json");
		reply("35005", ok("min39-jinju-arrival-35005.json"), new Reply(200, noData, 0, null),
				new Reply(200, "{}", 1500, null), new Reply(503, "<html/>", 0, null),
				new Reply(200, "{\"resultCode\":\"99\",\"resultMsg\":\"SERVICE ERROR\"}", 0, null),
				new Reply(429, "", 0, "30"), ok("min39-jinju-arrival-35005.json"));
		String arrivalsUri = "/api/v1/stops/" + stop("35005") + "/arrivals";

		// 정상: 탑승을 만든다.
		JsonNode arrival = ok(arrivalsUri, "StopArrivals").at("/arrivals/0");
		String rideId = created(arrival.get("boardingRouteStopId").asString(), s(occurrence(ROUTE_120, "2", 30)),
				null);
		perform(post("/api/v1/rides/" + rideId + "/board").contentType(MediaType.APPLICATION_JSON)
			.content("{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}"));

		// 명시적 데이터 없음: 오류가 아니라 0건, 관측 시각 없음.
		JsonNode empty = ok(arrivalsUri, "StopArrivals");
		assertThat(empty.get("arrivals")).isEmpty();
		assertThat(empty.at("/meta/freshnessState").asString()).isEqualTo("UNKNOWN");
		assertActiveRide(rideId);

		// 시간 초과·HTTP 오류·알 수 없는 결과 코드: 504. 호출 제한: 429 + Retry-After.
		assertError(perform(get(arrivalsUri)), 504, "UPSTREAM_TIMEOUT");
		assertError(perform(get(arrivalsUri)), 504, "UPSTREAM_TIMEOUT");
		assertError(perform(get(arrivalsUri)), 504, "UPSTREAM_TIMEOUT");
		MvcResult limited = perform(get(arrivalsUri));
		assertError(limited, 429, "RATE_LIMITED");
		assertThat(limited.getResponse().getHeader("Retry-After")).isEqualTo("30");
		assertActiveRide(rideId);

		// 복구: 실패를 저장하지 않으므로 다시 원천을 부르고 같은 후보가 보인다.
		int before = REQUESTS.get();
		JsonNode recovered = ok(arrivalsUri, "StopArrivals");
		assertThat(REQUESTS.get()).isEqualTo(before + 1);
		assertThat(recovered.at("/arrivals/0/boardingRouteStopId").asString())
			.isEqualTo(arrival.get("boardingRouteStopId").asString());

		// 원천 장애 동안 Ride는 그대로이고 중복 탑승도 생기지 않는다.
		assertActiveRide(rideId);
		MvcResult duplicate = perform(post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON)
			.content(JSON.writeValueAsString(Map.of("boardingRouteStopId", arrival.get("boardingRouteStopId").asString(),
					"destinationRouteStopId", s(occurrence(ROUTE_120, "2", 31))))));
		assertError(duplicate, 409, "CONFLICT");
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.ride WHERE id = :r AND status = 'RIDING'")
			.param("r", UUID.fromString(rideId)).query(Integer.class).single()).isEqualTo(1);
		perform(post("/api/v1/rides/" + rideId + "/complete"));
	}

	@Test
	void concurrentRequestsForOneStopCallTheSourceOnce() throws Exception {
		reply("35005", new Reply(200, body("min39-jinju-arrival-35005.json"), 300, null));
		String uri = "/api/v1/stops/" + stop("35005") + "/arrivals";
		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			tokens.add(register());
		}
		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (String t : tokens) {
				results.add(pool.submit(() -> mvc.perform(get(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + t))
					.andReturn().getResponse().getStatus()));
			}
			for (Future<Integer> result : results) {
				assertThat(result.get(10, TimeUnit.SECONDS)).isEqualTo(200);
			}
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(REQUESTS).as("동시 요청은 원천 호출 1회로 묶음(TTL 미설정)").hasValue(1);
	}

	// 도움 함수 -------------------------------------------------------------------------

	private static Reply next(String stop) {
		synchronized (REPLIES) {
			List<Reply> queue = REPLIES.get(stop);
			if (queue == null || queue.isEmpty()) {
				return new Reply(500, "", 0, null);
			}
			return queue.size() == 1 ? queue.get(0) : queue.remove(0);
		}
	}

	private static void reply(String stop, Reply... replies) {
		synchronized (REPLIES) {
			REPLIES.put(stop, new ArrayList<>(List.of(replies)));
		}
	}

	private static Reply ok(String fixture) throws Exception {
		return new Reply(200, body(fixture), 0, null);
	}

	/** Data 원본 envelope의 response 부분(원천이 보낸 본문). */
	private static String body(String fixture) throws Exception {
		return JSON.writeValueAsString(JSON.readTree(FIXTURES.resolve(fixture).toFile()).get("response"));
	}

	private void assertActiveRide(String rideId) throws Exception {
		MvcResult result = perform(get("/api/v1/rides/active"));
		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		JsonNode active = JSON.readTree(result.getResponse().getContentAsString());
		assertThat(contract.validateComponent("Ride", JSON.writeValueAsString(active.get("ride")))).isEmpty();
		assertThat(active.at("/ride/rideId").asString()).isEqualTo(rideId);
		assertThat(active.at("/ride/status").asString()).isEqualTo("RIDING");
	}

	private String created(String boarding, String destination, String candidate) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("boardingRouteStopId", boarding);
		body.put("destinationRouteStopId", destination);
		body.put("candidateVehicleId", candidate);
		MvcResult result = perform(post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body)));
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(201);
		assertThat(contract.validateComponent("Ride", raw)).isEmpty();
		return JSON.readTree(raw).get("rideId").asString();
	}

	private JsonNode ride(MockHttpServletRequestBuilder request) throws Exception {
		MvcResult result = perform(request);
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(200);
		assertThat(contract.validateComponent("Ride", raw)).isEmpty();
		return JSON.readTree(raw);
	}

	private long stop(String bstaSrvcId) {
		return jdbc.sql("SELECT id FROM jinjubus.stop WHERE source_mode = 'LIVE' AND source_stop_id = :id")
			.param("id", "JINJU:stop:" + bstaSrvcId).query(Long.class).single();
	}

	private long occurrence(String sourceRouteId, String direction, int sequence) {
		return jdbc.sql("""
				SELECT rs.id FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_mode = 'LIVE' AND r.source_route_id = :route AND rs.direction = :direction
				  AND rs.stop_sequence = :sequence""").param("route", sourceRouteId).param("direction", direction)
			.param("sequence", sequence).query(Long.class).single();
	}

	private long vehicle(String vehicleNo) {
		return id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', '" + vehicleNo
				+ "') ON CONFLICT (source_mode, vehicle_no) DO UPDATE SET vehicle_no = EXCLUDED.vehicle_no RETURNING id");
	}

	private long id(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private JsonNode ok(String uri, String schema) throws Exception {
		MvcResult result = perform(get(uri));
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as("%s → %s", uri, raw).isEqualTo(200);
		assertThat(contract.validateComponent(schema, raw)).as("%s 계약", uri).isEmpty();
		return JSON.readTree(raw);
	}

	private void assertError(MvcResult result, int status, String code) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(JSON.readTree(raw).get("code").asString()).isEqualTo(code);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
	}

	private MvcResult perform(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
	}

	private String register() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andReturn();
		return JSON.readTree(result.getResponse().getContentAsString()).get("token").asString();
	}

	private static List<String> texts(JsonNode array) {
		List<String> values = new ArrayList<>();
		array.forEach(n -> values.add(n.asString()));
		return values;
	}

	private static List<String> texts(JsonNode array, String field) {
		List<String> values = new ArrayList<>();
		array.forEach(n -> values.add(n.get(field).asString()));
		return values;
	}

	private static String s(long id) {
		return Long.toString(id);
	}

	record Reply(int status, String body, long delayMillis, String retryAfter) {
	}
}
