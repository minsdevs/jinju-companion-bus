package io.github.minsdevs.jinjubus.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import io.github.minsdevs.jinjubus.support.MutableClock;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-53 평가 저장·재전송·동시 요청·공개 자격·집계(4↔5건, 30일 경계). 실제 DB를 쓰며 동시 요청 시험 때문에
 * 롤백 대신 테스트마다 새 노선·차량·설치로 데이터를 나눈다. 완료 Ride는 Ride API(MIN-49) 대신 DB에 직접 만든다.
 */
@SpringBootTest(properties = "jinjubus.data.source-mode=LIVE")
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, RatingApiTests.Clocks.class })
@ExtendWith(OutputCaptureExtension.class)
class RatingApiTests {

	static final Instant START = Instant.parse("2026-10-15T00:00:00Z");

	private static OpenApiDocument contract;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private MutableClock clock;

	private final JsonMapper json = JsonMapper.builder().build();

	private Installation a;

	private Installation b;

	private long route;

	private long boarding;

	private long destination;

	private long vehicle;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void seed() throws Exception {
		clock.set(START);
		String u = UUID.randomUUID().toString().substring(0, 8);
		a = register();
		b = register();
		long s1 = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'S1-" + u + "', 'S1') RETURNING id");
		long s2 = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'S2-" + u + "', 'S2') RETURNING id");
		route = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'R-" + u + "', '7') RETURNING id");
		boarding = id("INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id) VALUES (" + route + ", '0', 1, " + s1 + ") RETURNING id");
		destination = id("INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id) VALUES (" + route + ", '0', 2, " + s2 + ") RETURNING id");
		vehicle = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', 'V-" + u + "') RETURNING id");
	}

	// 사유 목록 -----------------------------------------------------------------

	@Test
	void reasonsComeFromServer() throws Exception {
		MvcResult result = perform(get("/api/v1/rating-reasons"), a);
		JsonNode body = json.readTree(result.getResponse().getContentAsString());

		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		assertThat(contract.validate("/paths/~1api~1v1~1rating-reasons/get/responses/200/content/application~1json/schema",
				body)).isEmpty();
		assertThat(body.at("/items/0/code").asString()).isEqualTo("FRIENDLY");
		assertThat(body.at("/items/0/label").asString()).isEqualTo("기사님이 불친절했어요");
		assertThat(body.at("/items/0/allowsText").asBoolean()).isFalse();
	}

	// 저장 ------------------------------------------------------------------------

	@Test
	void fivePointsWithoutReasonIsPublic() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);

		JsonNode rating = body(submit(a, ride, "{\"score\":5,\"reasonCodes\":[],\"otherText\":null}"), 201);

		assertThat(rating.get("score").asInt()).isEqualTo(5);
		assertThat(rating.get("reasonCodes")).isEmpty();
		assertThat(rating.get("hasOtherText").asBoolean()).isFalse();
		assertThat(rating.get("publicEligible").asBoolean()).isTrue();
		assertThat(rating.get("excludedReason").isNull()).isTrue();
		assertThat(rating.get("createdAt").asString()).isEqualTo("2026-10-15T09:00:00+09:00");
	}

	@Test
	void otherTextIsStoredPrivatelyAndNeverReturnedOrLogged(CapturedOutput output) throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		String text = "에어컨이 너무 셌어요 비공개 메모";

		MvcResult result = submit(a, ride, "{\"score\":2,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"  " + text + "  \"}");

		JsonNode rating = body(result, 201);
		assertThat(rating.get("hasOtherText").asBoolean()).isTrue();
		assertThat(result.getResponse().getContentAsString()).doesNotContain(text);
		assertThat(output.getAll()).doesNotContain(text);
		assertThat(jdbc.sql("SELECT other_text FROM jinjubus.rating WHERE ride_id = :r").param("r", ride)
			.query(String.class).single()).as("앞뒤 공백은 빼고 저장").isEqualTo(text);
	}

	@Test
	void sameContentReplayReturnsFirstAndDifferentContentConflicts() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		String request = "{\"score\":3,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"좌석이 불편\"}";
		JsonNode first = body(submit(a, ride, request), 201);
		clock.advance(Duration.ofMinutes(3));

		JsonNode replay = body(submit(a, ride, request), 200);
		// 공백만 다른 글은 같은 내용으로 본다.
		body(submit(a, ride, "{\"score\":3,\"reasonCodes\":[\"OTHER\"],\"otherText\":\" 좌석이 불편 \"}"), 200);

		assertThat(replay.get("createdAt").asString()).isEqualTo(first.get("createdAt").asString());
		error(submit(a, ride, "{\"score\":4,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"좌석이 불편\"}"), 409);
		error(submit(a, ride, "{\"score\":3,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"다른 글\"}"), 409);
		error(submit(a, ride, "{\"score\":3,\"reasonCodes\":[\"OTHER\"],\"otherText\":null}"), 409);
		assertThat(ratingCount(ride)).isEqualTo(1);
	}

	@Test
	void blankOtherTextMeansNoText() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);

		JsonNode rating = body(submit(a, ride, "{\"score\":1,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"   \"}"), 201);

		assertThat(rating.get("hasOtherText").asBoolean()).isFalse();
		body(submit(a, ride, "{\"score\":1,\"reasonCodes\":[\"OTHER\"]}"), 200);
	}

	@Test
	void otherTextLimitIsOneHundredCharacters() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		error(submit(a, ride, "{\"score\":2,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"" + "가".repeat(101) + "\"}"), 400);

		body(submit(a, ride, "{\"score\":2,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"" + "가".repeat(100) + "\"}"), 201);
	}

	@ParameterizedTest
	@ValueSource(strings = { "{\"reasonCodes\":[]}", "{\"score\":0,\"reasonCodes\":[]}", "{\"score\":6,\"reasonCodes\":[]}",
			"{\"score\":4.5,\"reasonCodes\":[\"OTHER\"]}", "{\"score\":3}", "{\"score\":3,\"reasonCodes\":[]}",
			"{\"score\":5,\"reasonCodes\":[\"OTHER\"]}", "{\"score\":3,\"reasonCodes\":[\"OTHER\",\"OTHER\"]}",
			"{\"score\":3,\"reasonCodes\":[\"DIRTY\"]}", "{\"score\":5,\"reasonCodes\":[],\"otherText\":\"글\"}",
			"{\"score\":2,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"줄\\n바꿈\"}", "{\"score\":\"abc\",\"reasonCodes\":[]}",
			"not json" })
	void invalidRatingsAreRejectedAndNotStored(String request) throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);

		error(submit(a, ride, request), 400);

		assertThat(ratingCount(ride)).isZero();
	}

	@Test
	void onlyOwnCompletedRideCanBeRated() throws Exception {
		String request = "{\"score\":5,\"reasonCodes\":[]}";
		for (String status : List.of("SELECTED", "RIDING", "CANCELLED", "EXPIRED")) {
			UUID ride = ride(a, "LIVE", status, "CONFIRMED", vehicle);
			error(submit(a, ride, request), 409);
			assertThat(ratingCount(ride)).as(status).isZero();
		}
		UUID mine = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		error(submit(b, mine, request), 404);
		error(submit(a, UUID.randomUUID(), request), 404);
		error(perform(post("/api/v1/rides/not-a-uuid/rating").contentType(MediaType.APPLICATION_JSON).content(request), a), 404);
		assertThat(ratingCount(mine)).isZero();
	}

	@Test
	void demoAndUnconfirmedVehicleAreStoredButNotPublic() throws Exception {
		JsonNode demo = body(submit(a, completedRide(a, "DEMO", "CONFIRMED", vehicle), "{\"score\":5,\"reasonCodes\":[]}"), 201);
		JsonNode uncertain = body(submit(a, completedRide(a, "LIVE", "UNCERTAIN", vehicle), "{\"score\":5,\"reasonCodes\":[]}"), 201);
		JsonNode noVehicle = body(submit(a, completedRide(a, "LIVE", "CONFIRMED", null), "{\"score\":5,\"reasonCodes\":[]}"), 201);

		assertThat(demo.get("excludedReason").asString()).isEqualTo("DEMO_DATA");
		assertThat(uncertain.get("excludedReason").asString()).isEqualTo("VEHICLE_NOT_CONFIRMED");
		assertThat(noVehicle.get("excludedReason").asString()).isEqualTo("VEHICLE_NOT_CONFIRMED");
		assertThat(List.of(demo, uncertain, noVehicle)).allSatisfy(r -> assertThat(r.get("publicEligible").asBoolean()).isFalse());
	}

	@Test
	void rideShowsSubmittedAfterRating() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		JsonNode before = json.readTree(perform(get("/api/v1/rides/" + ride), a).getResponse().getContentAsString());

		submit(a, ride, "{\"score\":5,\"reasonCodes\":[]}");
		JsonNode after = json.readTree(perform(get("/api/v1/rides/" + ride), a).getResponse().getContentAsString());

		assertThat(before.at("/rating/canSubmit").asBoolean()).isTrue();
		assertThat(after.at("/rating/canSubmit").asBoolean()).isFalse();
		assertThat(after.at("/rating/submitted").asBoolean()).isTrue();
	}

	// 동시 요청 --------------------------------------------------------------------

	@Test
	void concurrentSameRatingIsStoredOnce() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		String request = "{\"score\":2,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"동시 재시도\"}";

		List<MvcResult> results = parallel(8, () -> submit(a, ride, request));

		assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 201).hasSize(1);
		assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 200).hasSize(7);
		assertThat(ratingCount(ride)).isEqualTo(1);
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.rating_reason_selection s JOIN jinjubus.rating r ON r.id = s.rating_id WHERE r.ride_id = :r")
			.param("r", ride).query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void concurrentDifferentRatingsKeepOnlyFirst() throws Exception {
		UUID ride = completedRide(a, "LIVE", "CONFIRMED", vehicle);
		List<Callable<MvcResult>> calls = new ArrayList<>();
		for (int score = 1; score <= 4; score++) {
			String request = "{\"score\":" + score + ",\"reasonCodes\":[\"OTHER\"]}";
			calls.add(() -> submit(a, ride, request));
		}
		calls.add(() -> submit(a, ride, "{\"score\":5,\"reasonCodes\":[]}"));

		List<MvcResult> results = parallel(calls);

		assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 201).hasSize(1);
		assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 409).hasSize(4);
		assertThat(ratingCount(ride)).isEqualTo(1);
	}

	// 집계 -------------------------------------------------------------------------

	@Test
	void fourRatingsHaveNoScoreAndFifthPublishes() throws Exception {
		for (int i = 0; i < 4; i++) {
			submit(a, completedRide(a, "LIVE", "CONFIRMED", vehicle), "{\"score\":4,\"reasonCodes\":[\"OTHER\"]}");
		}
		// 공개 대상이 아닌 평가는 세지 않는다.
		submit(a, completedRide(a, "DEMO", "CONFIRMED", vehicle), "{\"score\":1,\"reasonCodes\":[\"OTHER\"]}");
		submit(a, completedRide(a, "LIVE", "UNCERTAIN", vehicle), "{\"score\":1,\"reasonCodes\":[\"OTHER\"]}");
		JsonNode four = summary();
		assertThat(four.get("displayState").asString()).isEqualTo("INSUFFICIENT");
		assertThat(four.get("publicCount").asInt()).isEqualTo(4);
		assertThat(four.get("score").isNull()).isTrue();

		submit(a, completedRide(a, "LIVE", "CONFIRMED", vehicle), "{\"score\":5,\"reasonCodes\":[]}");
		JsonNode five = summary();

		assertThat(five.get("displayState").asString()).isEqualTo("PUBLISHED");
		assertThat(five.get("score").decimalValue()).isEqualByComparingTo("4.2");
		JsonNode detail = json.readTree(perform(get("/api/v1/vehicles/" + vehicle + "/ratings?routeId=" + route), a)
			.getResponse().getContentAsString());
		assertThat(detail.at("/reasonCounts/0/count").asInt()).isEqualTo(4);
	}

	@Test
	void thirtyDayWindowIncludesBoundaryAndExcludesAfter() throws Exception {
		for (int i = 0; i < 5; i++) {
			submit(a, completedRide(a, "LIVE", "CONFIRMED", vehicle), "{\"score\":5,\"reasonCodes\":[]}");
		}

		clock.set(START.plus(Duration.ofDays(30)));
		JsonNode boundary = summary();
		clock.set(START.plus(Duration.ofDays(30)).plusSeconds(1));
		JsonNode after = summary();

		assertThat(boundary.get("displayState").asString()).isEqualTo("PUBLISHED");
		assertThat(boundary.get("score").decimalValue()).isEqualByComparingTo("5.0");
		assertThat(after.get("displayState").asString()).isEqualTo("NO_RATINGS");
	}

	// helpers -----------------------------------------------------------------------

	private JsonNode summary() throws Exception {
		MvcResult result = perform(get("/api/v1/vehicles/" + vehicle + "/rating-summary?routeId=" + route), a);
		String raw = result.getResponse().getContentAsString();
		assertThat(contract.validateComponent("RatingSummary", raw)).isEmpty();
		return json.readTree(raw);
	}

	private MvcResult submit(Installation installation, UUID ride, String request) throws Exception {
		return perform(post("/api/v1/rides/" + ride + "/rating").contentType(MediaType.APPLICATION_JSON).content(request),
				installation);
	}

	private MvcResult perform(MockHttpServletRequestBuilder request, Installation installation) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + installation.token())).andReturn();
	}

	private JsonNode body(MvcResult result, int status) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(contract.validateComponent("Rating", raw)).as("Rating 계약").isEmpty();
		return json.readTree(raw);
	}

	private void error(MvcResult result, int status) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
	}

	private UUID completedRide(Installation owner, String mode, String verification, Long vehicleId) {
		return ride(owner, mode, "COMPLETED", verification, vehicleId);
	}

	/** 상태에 맞는 시각을 채운 Ride. 진행 중(SELECTED·RIDING)은 설치당 하나라 테스트마다 한 번만 쓴다. */
	private UUID ride(Installation owner, String mode, String status, String verification, Long vehicleId) {
		boolean boarded = List.of("RIDING", "COMPLETED", "CANCELLED").contains(status);
		boolean ended = List.of("COMPLETED", "CANCELLED", "EXPIRED").contains(status);
		boolean verified = boarded;
		if (List.of("SELECTED", "RIDING").contains(status)) {
			jdbc.sql("UPDATE jinjubus.ride SET status = 'CANCELLED', ended_at = now() WHERE installation_id = :i AND status IN ('SELECTED', 'RIDING')")
				.param("i", owner.id()).update();
		}
		return jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, vehicle_id, status,
					verification_method, verification_result, boarded_at, ended_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), :mode, :route, '0', :b, :d, :vehicle, :status,
					CASE WHEN :verified THEN 'USER_CONFIRM' END, CASE WHEN :verified THEN :verification END,
					CASE WHEN :boarded THEN now() END, CASE WHEN :ended THEN now() END)
				RETURNING id
				""").param("inst", owner.id()).param("mode", mode).param("route", route).param("b", boarding)
			.param("d", destination).param("vehicle", vehicleId).param("status", status).param("verified", verified)
			.param("verification", verification).param("boarded", boarded).param("ended", ended)
			.query(UUID.class).single();
	}

	private int ratingCount(UUID ride) {
		return jdbc.sql("SELECT count(*) FROM jinjubus.rating WHERE ride_id = :r").param("r", ride)
			.query(Integer.class).single();
	}

	private Installation register() throws Exception {
		JsonNode body = json.readTree(mvc.perform(post("/api/v1/installations")).andReturn().getResponse()
			.getContentAsString());
		return new Installation(UUID.fromString(body.get("installationId").asString()), body.get("token").asString());
	}

	private long id(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private static <T> List<T> parallel(int count, Callable<T> call) throws Exception {
		List<Callable<T>> calls = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			calls.add(call);
		}
		return parallel(calls);
	}

	private static <T> List<T> parallel(List<Callable<T>> calls) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(calls.size());
		try {
			List<Future<T>> futures = new ArrayList<>();
			for (Callable<T> call : calls) {
				futures.add(pool.submit(call));
			}
			List<T> results = new ArrayList<>();
			for (Future<T> future : futures) {
				results.add(future.get());
			}
			return results;
		}
		finally {
			pool.shutdown();
		}
	}

	private record Installation(UUID id, String token) {
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Clocks {

		@Bean
		@Primary
		MutableClock ratingTestClock() {
			return new MutableClock(START, ZoneId.of("Asia/Seoul"));
		}
	}
}
