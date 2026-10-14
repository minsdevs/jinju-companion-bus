package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-45 · MIN-44 정적 seed 통합. Data가 넘긴 data/seeds/min44/upsert-static.sql을 그대로 실제 PostgreSQL
 * (빈 DB + migration)에 두 번 적용하고, 실제 진주 110/0·120/0 노선·정류장으로 조회·목적지 규칙을 확인한다.
 *
 * seed는 정적 원본에서 왔다는 뜻의 LIVE이며 실시간 도착(MIN-52)·LIVE 탑승 확인을 켜지 않는다.
 * 그래서 도착 조회와 차량 후보는 쓰지 않고, 목적지는 candidateVehicleId 없이 선택만 확인한다.
 * seed가 트랜잭션을 직접 열고 닫으므로 테스트 롤백을 쓰지 않는다(같은 seed 재적용은 결과가 같다).
 */
@SpringBootTest(properties = "jinjubus.data.source-mode=LIVE")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class StaticSeedApiTests {

	private static final Path SEED = Path.of("..", "data", "seeds", "min44", "upsert-static.sql");

	private static final String ROUTE_110 = "JINJU:route:110:0";

	private static final String ROUTE_120 = "JINJU:route:120:0";

	private static OpenApiDocument contract;

	private static String seedSql;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private DataSource dataSource;

	private final JsonMapper json = JsonMapper.builder().build();

	private String token;

	@BeforeAll
	static void load() throws Exception {
		contract = OpenApiDocument.load();
		seedSql = Files.readString(SEED, StandardCharsets.UTF_8);
	}

	@BeforeEach
	void seed() throws Exception {
		applySeed();
		token = register();
	}

	// seed 적용 -----------------------------------------------------------------

	@Test
	void seedAppliedTwiceKeepsSameRowsAndIds() throws Exception {
		List<Map<String, Object>> first = seedRows();
		applySeed();
		List<Map<String, Object>> second = seedRows();

		assertThat(second).isEqualTo(first);
		assertThat(count("SELECT count(*) FROM jinjubus.route WHERE source_route_id LIKE 'JINJU:route:%'")).isEqualTo(2);
		assertThat(count("SELECT count(*) FROM jinjubus.stop WHERE source_stop_id LIKE 'JINJU:stop:%'")).isEqualTo(111);
		assertThat(count("""
				SELECT count(*) FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_route_id LIKE 'JINJU:route:%'""")).isEqualTo(121);
		assertThat(count("""
				SELECT count(*) FROM jinjubus.route_stop rs
				LEFT JOIN jinjubus.stop s ON s.id = rs.stop_id LEFT JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE s.id IS NULL OR r.id IS NULL""")).isZero();
		assertThat(count("""
				SELECT count(*) FROM jinjubus.stop
				WHERE source_stop_id LIKE 'JINJU:stop:%' AND (latitude IS NULL OR longitude IS NULL)""")).isZero();
	}

	// 조회 API -------------------------------------------------------------------

	@Test
	void sameNameOppositeStopsAreSeparateInSearch() throws Exception {
		JsonNode body = ok("/api/v1/stops?query={q}", "StopList", "진주시청");

		assertThat(body.get("sourceMode").asString()).isEqualTo("LIVE");
		assertThat(field(body.get("items"), "name")).containsExactly("진주시청", "진주시청");
		assertThat(field(body.get("items"), "stopId")).containsExactlyInAnyOrder(s(stop("35005")), s(stop("35006")));
	}

	@Test
	void nearbyFindsBothSidesByDistance() throws Exception {
		// 35006(진주시청) 좌표에서 찾으면 자기 자신이 먼저, 반대편 35005가 다음.
		JsonNode body = ok("/api/v1/stops/nearby?lat=35.17965891&lng=128.10856153&radiusM=150", "StopList");

		assertThat(field(body.get("items"), "stopId")).containsExactly(s(stop("35006")), s(stop("35005")));
		assertThat(body.at("/items/0/distanceM").asInt()).isLessThan(5);
	}

	@Test
	void routeStopsFollowSourceDirectionAndSequence() throws Exception {
		long route = route(ROUTE_120);
		JsonNode out = ok("/api/v1/routes/" + route + "/stops?direction=1", "RouteStops");
		JsonNode back = ok("/api/v1/routes/" + route + "/stops?direction=2", "RouteStops");

		assertThat(out.get("routeNo").asString()).isEqualTo("120");
		assertThat(out.at("/direction/label").isNull()).isTrue();
		assertThat(out.get("stops")).hasSize(46);
		assertThat(back.get("stops")).hasSize(46);
		assertThat(out.at("/stops/19/sequence").asInt()).isEqualTo(20);
		assertThat(out.at("/stops/19/stopId").asString()).isEqualTo(s(stop("35006")));
		assertThat(back.at("/stops/25/sequence").asInt()).isEqualTo(26);
		assertThat(back.at("/stops/25/stopId").asString()).isEqualTo(s(stop("35005")));
		// 같은 방향 목록에는 반대편 시청이 없다.
		assertThat(field(out.get("stops"), "stopId")).doesNotContain(s(stop("35005")));
		assertThat(field(back.get("stops"), "stopId")).doesNotContain(s(stop("35006")));

		JsonNode shortRoute = ok("/api/v1/routes/" + route(ROUTE_110) + "/stops?direction=2", "RouteStops");
		assertThat(shortRoute.get("stops")).hasSize(15);
	}

	@Test
	void unknownDirectionOfSeedRouteIsNotFound() throws Exception {
		MvcResult result = perform(get("/api/v1/routes/" + route(ROUTE_120) + "/stops?direction=0"));

		assertError(result, 404, "NOT_FOUND");
	}

	// 목적지 선택 -----------------------------------------------------------------

	@Test
	void destinationMustBeLaterOnSameRouteAndDirection() throws Exception {
		long boarding = occurrence(ROUTE_120, "1", 20); // 진주시청 35006

		// 같은 이름 반대편(방향 2의 35005), 이전 정류장, 탑승 정류장 자신, 다른 노선은 거부
		assertError(create(boarding, occurrence(ROUTE_120, "2", 26)), 400, "VALIDATION_ERROR");
		assertError(create(boarding, occurrence(ROUTE_120, "1", 19)), 400, "VALIDATION_ERROR");
		assertError(create(boarding, boarding), 400, "VALIDATION_ERROR");
		assertError(create(boarding, occurrence(ROUTE_110, "1", 14)), 400, "VALIDATION_ERROR");

		// 같은 노선·방향의 이후 정류장은 선택된다.
		MvcResult created = create(boarding, occurrence(ROUTE_120, "1", 21));
		String raw = created.getResponse().getContentAsString();
		assertThat(created.getResponse().getStatus()).as(raw).isEqualTo(201);
		assertThat(contract.validateComponent("Ride", raw)).isEmpty();
		JsonNode ride = json.readTree(raw);
		assertThat(ride.get("sourceMode").asString()).isEqualTo("LIVE");
		assertThat(ride.at("/boarding/routeStopId").asString()).isEqualTo(s(boarding));
		assertThat(ride.at("/destination/sequence").asInt()).isEqualTo(21);
		perform(post("/api/v1/rides/" + ride.get("rideId").asString() + "/cancel"));
	}

	@Test
	void lastStopHasNoLaterDestination() throws Exception {
		long last = occurrence(ROUTE_120, "1", 46);

		assertError(create(last, occurrence(ROUTE_120, "1", 1)), 400, "VALIDATION_ERROR");
	}

	// 도움 함수 -------------------------------------------------------------------

	private void applySeed() throws Exception {
		try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
			statement.execute(seedSql);
		}
	}

	private List<Map<String, Object>> seedRows() {
		List<Map<String, Object>> rows = new ArrayList<>();
		rows.addAll(jdbc.sql("""
				SELECT id, source_route_id, route_no, name FROM jinjubus.route
				WHERE source_route_id LIKE 'JINJU:route:%' ORDER BY id""").query().listOfRows());
		rows.addAll(jdbc.sql("""
				SELECT id, source_stop_id, name, latitude, longitude FROM jinjubus.stop
				WHERE source_stop_id LIKE 'JINJU:stop:%' ORDER BY id""").query().listOfRows());
		rows.addAll(jdbc.sql("""
				SELECT rs.id, rs.route_id, rs.direction, rs.stop_sequence, rs.stop_id
				FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_route_id LIKE 'JINJU:route:%' ORDER BY rs.id""").query().listOfRows());
		return rows;
	}

	private long route(String sourceRouteId) {
		return jdbc.sql("SELECT id FROM jinjubus.route WHERE source_mode = 'LIVE' AND source_route_id = :id")
			.param("id", sourceRouteId).query(Long.class).single();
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

	private int count(String sql) {
		return jdbc.sql(sql).query(Integer.class).single();
	}

	private MvcResult create(long boarding, long destination) throws Exception {
		String body = json.writeValueAsString(Map.of("boardingRouteStopId", s(boarding), "destinationRouteStopId",
				s(destination)));
		return perform(post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private JsonNode ok(String uri, String schema, Object... vars) throws Exception {
		MvcResult result = perform(get(uri, vars));
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as("%s → %s", uri, raw).isEqualTo(200);
		assertThat(contract.validateComponent(schema, raw)).as("%s 계약", uri).isEmpty();
		return json.readTree(raw);
	}

	private void assertError(MvcResult result, int status, String code) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(json.readTree(raw).get("code").asString()).isEqualTo(code);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
	}

	private MvcResult perform(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
	}

	private String register() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("token").asString();
	}

	private static String s(long id) {
		return Long.toString(id);
	}

	private static List<String> field(JsonNode array, String name) {
		List<String> values = new ArrayList<>();
		array.forEach(item -> values.add(item.get(name).asString()));
		return values;
	}
}
