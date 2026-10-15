package io.github.minsdevs.jinjubus.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.support.MutableClock;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-53 · Data MIN-60이 넘긴 경계·제외 20사례(data/fixtures/min60-synthetic.json)를 실제 PostgreSQL에 넣고
 * 공개 요약 API 결과를 Data의 독립 기대값과 대조한다. 사례마다 새 노선·차량을 만들어 서로 섞이지 않게 한다.
 *
 * <p>같은 Ride의 두 번째 평가는 DB(UNIQUE ride_id)가 막는다. 그래서 충돌 중복은 저장 단계에서 409로 거부되고
 * 처음 평가만 남는다. Data의 "충돌 중복 전체 제외"는 저장 행 재생(ledger) 규칙이라 이 사례만 서버 동작으로 확인한다.
 */
@SpringBootTest(properties = "jinjubus.data.source-mode=LIVE")
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, RatingSyntheticCasesTests.Clocks.class })
class RatingSyntheticCasesTests {

	private static final Path FIXTURE = Path.of("..", "data", "fixtures", "min60-synthetic.json");

	private static final String CONFLICTING_DUPLICATE = "conflicting-duplicate-not-first-wins";

	private static JsonNode fixture;

	private final JsonMapper json = JsonMapper.builder().build();

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private MutableClock clock;

	@BeforeAll
	static void loadFixture() throws Exception {
		fixture = JsonMapper.builder().build().readTree(Files.readString(FIXTURE));
	}

	@Test
	void fixtureUsesCurrentPolicy() {
		assertThat(fixture.get("kind").asString()).isEqualTo("SYNTHETIC_TEST_ONLY_NOT_API_RESPONSE");
		assertThat(fixture.get("policyVersion").asString()).isEqualTo(RatingProperties.DEFAULT_POLICY_VERSION);
		assertThat(fixture.get("cases")).hasSize(20);
	}

	@Test
	void publicSummaryMatchesDataExpectations() throws Exception {
		clock.set(OffsetDateTime.parse(fixture.get("now").asString()).toInstant());
		String token = register();

		for (JsonNode c : fixture.get("cases")) {
			String name = c.get("id").asString();
			Case target = createCase(name, c);
			JsonNode summary = summary(token, target);

			JsonNode expected = c.get("expected");
			if (name.equals(CONFLICTING_DUPLICATE)) {
				// 서버: 같은 Ride의 다른 평가는 저장되지 않으므로 처음 5건이 공개된다.
				assertThat(summary.get("publicCount").asInt()).as(name).isEqualTo(5);
				assertThat(summary.get("displayState").asString()).as(name).isEqualTo("PUBLISHED");
				assertThat(summary.get("score").decimalValue()).as(name).isEqualByComparingTo("4.0");
				continue;
			}
			assertThat(summary.get("publicCount").asInt()).as(name).isEqualTo(expected.get("publicCount").asInt());
			assertThat(summary.get("displayState").asString()).as(name)
				.isEqualTo(expected.get("displayState").asString());
			if (expected.get("score").isNull()) {
				assertThat(summary.get("score").isNull()).as(name).isTrue();
			}
			else {
				assertThat(summary.get("score").decimalValue()).as(name)
					.isEqualByComparingTo(expected.get("score").decimalValue());
			}
		}
	}

	/** 사례 하나의 노선·차량·Ride·평가를 DB에 만든다. 같은 rideId가 다시 나오면 DB가 두 번째 평가를 거부해야 한다. */
	private Case createCase(String name, JsonNode c) {
		String u = UUID.randomUUID().toString().substring(0, 8);
		Map<String, Route> routes = new HashMap<>();
		Map<String, Long> vehicles = new HashMap<>();
		Map<String, UUID> rides = new HashMap<>();
		for (JsonNode r : c.get("ratings")) {
			Route route = routes.computeIfAbsent(r.get("routeId").asString(), key -> route(key + "-" + u));
			long vehicle = vehicles.computeIfAbsent(r.get("vehicleId").asString(),
					key -> id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', '" + key + "-" + u
							+ "') RETURNING id"));
			String rideKey = r.get("rideId").asString();
			UUID ride = rides.get(rideKey);
			if (ride != null) {
				assertThatThrownBy(() -> rating(ride, r)).as(name + " 같은 Ride 두 번째 평가")
					.isInstanceOf(DuplicateKeyException.class);
				continue;
			}
			UUID created = ride(route, vehicle, r);
			rides.put(rideKey, created);
			JsonNode score = r.get("score");
			if (!score.isIntegralNumber() || score.asInt() < 1 || score.asInt() > 5) {
				assertThatThrownBy(() -> rating(created, r)).as(name + " 잘못된 점수")
					.isInstanceOf(DataAccessException.class);
				continue;
			}
			rating(created, r);
		}
		String routeKey = fixture.get("routeId").asString();
		String vehicleKey = fixture.get("vehicleId").asString();
		Route route = routes.computeIfAbsent(routeKey, key -> route(key + "-" + u));
		long vehicle = vehicles.computeIfAbsent(vehicleKey,
				key -> id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', '" + key + "-" + u
						+ "') RETURNING id"));
		return new Case(route.id(), vehicle);
	}

	private Route route(String sourceRouteId) {
		long route = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', '"
				+ sourceRouteId + "', '0') RETURNING id");
		long s1 = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'S1-" + sourceRouteId
				+ "', 'S1') RETURNING id");
		long s2 = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'S2-" + sourceRouteId
				+ "', 'S2') RETURNING id");
		long boarding = id("INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id) VALUES ("
				+ route + ", '0', 1, " + s1 + ") RETURNING id");
		long destination = id("INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id) VALUES ("
				+ route + ", '0', 2, " + s2 + ") RETURNING id");
		return new Route(route, boarding, destination);
	}

	/** 사례의 Ride 상태대로 시각을 채운다. 진행 중 Ride는 설치당 하나라 Ride마다 설치를 새로 만든다. */
	private UUID ride(Route route, long vehicle, JsonNode r) {
		String status = r.get("rideStatus").asString();
		boolean ended = !status.equals("RIDING");
		UUID installation = jdbc
			.sql("INSERT INTO jinjubus.installation (token_hash) VALUES (sha256(convert_to(gen_random_uuid()::text, 'UTF8'))) RETURNING id")
			.query(UUID.class).single();
		return jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, vehicle_id, status,
					verification_method, verification_result, boarded_at, ended_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), :mode, :route, '0', :b, :d, :vehicle, :status,
					'USER_CONFIRM', :verification, now(), CASE WHEN :ended THEN now() END)
				RETURNING id
				""").param("inst", installation).param("mode", r.get("sourceMode").asString())
			.param("route", route.id()).param("b", route.boarding()).param("d", route.destination())
			.param("vehicle", vehicle).param("status", status)
			.param("verification", r.get("verificationResult").asString()).param("ended", ended)
			.query(UUID.class).single();
	}

	/** 공개 불가 평가는 DB 규칙(public_eligible = 제외 사유 없음)에 맞게 제외 사유를 채운다. */
	private void rating(UUID ride, JsonNode r) {
		boolean eligible = r.get("publicEligible").asBoolean();
		String excluded = eligible ? null
				: r.get("sourceMode").asString().equals("DEMO") ? "DEMO_DATA" : "VEHICLE_NOT_CONFIRMED";
		JsonNode score = r.get("score");
		Object value = score.isBoolean() ? score.asBoolean() : score.isIntegralNumber() ? score.asInt() : score.asString();
		jdbc.sql("""
				INSERT INTO jinjubus.rating (ride_id, score, public_eligible, excluded_reason, created_at)
				VALUES (:ride, :score, :eligible, :excluded, :created)
				""").param("ride", ride).param("score", value).param("eligible", eligible)
			.param("excluded", excluded).param("created", OffsetDateTime.parse(r.get("createdAt").asString()))
			.update();
	}

	private JsonNode summary(String token, Case target) throws Exception {
		MvcResult result = mvc
			.perform(get("/api/v1/vehicles/" + target.vehicle() + "/rating-summary?routeId=" + target.route())
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andReturn();
		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		return json.readTree(result.getResponse().getContentAsString());
	}

	private String register() throws Exception {
		return json.readTree(mvc.perform(post("/api/v1/installations")).andReturn().getResponse().getContentAsString())
			.get("token").asString();
	}

	private long id(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private record Route(long id, long boarding, long destination) {
	}

	private record Case(long route, long vehicle) {
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Clocks {

		@Bean
		@Primary
		MutableClock syntheticCasesClock() {
			return new MutableClock(Instant.parse("2026-10-16T00:00:00Z"), ZoneId.of("Asia/Seoul"));
		}
	}
}
