package io.github.minsdevs.jinjubus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-61 서버 보안 점검(10/21). 실제 HTTP 요청으로 소유권·토큰·차량 변경·완료 전 평가·비밀값 노출·호출 제한·입력 크기를
 * 확인한다. 기존 MIN-45·49·53 테스트가 다루는 세부 규칙(다른 설치 Ride 404, 기타 글 길이 등)은 대표 사례만 다시 본다.
 * 호출 제한 값은 이 테스트 전용(등록 3회/분, 도착 조회 5회/분)이며 운영 값이 아니다.
 * DEMO 시연 노선·정류장·도착 fixture(bootTestRun과 같은 자료)를 쓴다.
 */
@SpringBootTest(properties = { "spring.flyway.locations=classpath:db/migration,classpath:db/demo",
		"jinjubus.data.source-mode=DEMO", "jinjubus.demo.arrivals-resource=classpath:demo/arrivals.json",
		"jinjubus.limits.registrations-per-minute=3", "jinjubus.limits.arrivals-per-minute=5",
		"jinjubus.limits.max-request-bytes=4096" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class SecurityChecksTests {

	private static OpenApiDocument contract;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	private final JsonMapper json = JsonMapper.builder().build();

	private String client;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void newClient() {
		// 등록 제한은 접속 주소별이라 테스트마다 다른 주소를 쓴다.
		client = "10.61." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
	}

	// 호출 제한 -------------------------------------------------------------------------

	@Test
	void registrationIsLimitedPerClientAddress() throws Exception {
		for (int i = 0; i < 3; i++) {
			assertThat(registerFrom(client).getResponse().getStatus()).isEqualTo(201);
		}
		MvcResult limited = registerFrom(client);
		assertError(limited, 429, "RATE_LIMITED");
		assertThat(Long.parseLong(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1L, 60L);

		assertThat(registerFrom("10.62.0.1").getResponse().getStatus()).as("다른 주소는 영향 없음").isEqualTo(201);
	}

	@Test
	void arrivalsAreLimitedPerInstallation() throws Exception {
		String a = token(registerFrom(client));
		String b = token(registerFrom(client));
		String uri = "/api/v1/stops/" + demoStop() + "/arrivals";
		for (int i = 0; i < 5; i++) {
			assertThat(as(a, get(uri)).getResponse().getStatus()).isEqualTo(200);
		}
		MvcResult limited = as(a, get(uri));
		assertError(limited, 429, "RATE_LIMITED");
		assertThat(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();

		assertThat(as(b, get(uri)).getResponse().getStatus()).as("다른 설치는 영향 없음").isEqualTo(200);
		assertThat(as(a, get("/api/v1/stops?query=시연")).getResponse().getStatus())
			.as("429가 계약에 없는 조회는 제한하지 않음").isEqualTo(200);
	}

	// 입력 크기 ---------------------------------------------------------------------------

	@Test
	void oversizedBodyIsRejectedBeforeParsing() throws Exception {
		String a = token(registerFrom(client));
		long[] stops = demoOccurrences();
		String padding = "x".repeat(8_000);
		String body = "{\"boardingRouteStopId\":\"" + stops[0] + "\",\"destinationRouteStopId\":\"" + stops[2]
				+ "\",\"pad\":\"" + padding + "\"}";
		String small = "{\"boardingRouteStopId\":\"" + stops[0] + "\",\"destinationRouteStopId\":\"" + stops[2]
				+ "\",\"pad\":\"x\"}";

		MvcResult result = as(a, post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON).content(body));

		assertError(result, 400, "VALIDATION_ERROR");
		assertThat(result.getResponse().getContentAsString()).doesNotContain(padding.substring(0, 100));
		assertThat(result.getResponse().getContentAsString()).contains("body");
		// 같은 내용의 작은 본문은 정상 처리된다(크기 때문에만 거부됨을 확인).
		MvcResult ok = as(a, post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON).content(small));
		assertThat(ok.getResponse().getStatus()).as(ok.getResponse().getContentAsString()).isEqualTo(201);
	}

	// 소유권·토큰·차량 ---------------------------------------------------------------------

	@Test
	void otherInstallationCannotReadChangeOrRateRide() throws Exception {
		String owner = token(registerFrom(client));
		String other = token(registerFrom("10.63.0.1"));
		String ride = boardedDemoRide(owner);

		for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] { get("/api/v1/rides/" + ride),
				post("/api/v1/rides/" + ride + "/complete"), post("/api/v1/rides/" + ride + "/cancel"),
				post("/api/v1/rides/" + ride + "/rating").contentType(MediaType.APPLICATION_JSON)
					.content("{\"score\":5,\"reasonCodes\":[],\"otherText\":null}") }) {
			assertError(as(other, request), 404, "NOT_FOUND");
		}
		assertThat(json.readTree(as(owner, get("/api/v1/rides/" + ride)).getResponse().getContentAsString())
			.get("status").asString()).isEqualTo("RIDING");
	}

	@Test
	void missingForgedOrQueryTokensAreRejected() throws Exception {
		String forged = "A".repeat(43);
		assertError(mvc.perform(get("/api/v1/rides/active")).andReturn(), 401, "UNAUTHORIZED");
		assertError(as(forged, get("/api/v1/rides/active")), 401, "UNAUTHORIZED");
		String real = token(registerFrom(client));
		assertError(mvc.perform(get("/api/v1/rides/active").param("token", real)).andReturn(), 401, "UNAUTHORIZED");
		assertError(mvc.perform(get("/api/v1/rides/active").header(HttpHeaders.AUTHORIZATION, "Bearer " + real + "x"))
			.andReturn(), 401, "UNAUTHORIZED");
	}

	@Test
	void clientCannotSetVehicleOrVerificationThroughExtraFields() throws Exception {
		String owner = token(registerFrom(client));
		long uncertainVehicle = jdbc.sql("SELECT id FROM jinjubus.vehicle WHERE source_mode = 'DEMO' AND vehicle_no = 'DEMO-V2'")
			.query(Long.class).single();
		long[] stops = demoOccurrences();
		String body = json.writeValueAsString(Map.of("boardingRouteStopId", Long.toString(stops[0]),
				"destinationRouteStopId", Long.toString(stops[2]), "candidateVehicleId", Long.toString(uncertainVehicle),
				"vehicleId", Long.toString(uncertainVehicle), "status", "COMPLETED"));
		JsonNode created = json.readTree(as(owner, post("/api/v1/rides").header("Idempotency-Key",
				UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(body))
			.getResponse().getContentAsString());
		assertThat(created.get("status").asString()).isEqualTo("SELECTED");
		assertThat(created.get("vehicle").isNull()).as("UNCERTAIN 후보는 저장되지 않음").isTrue();

		String boardUri = "/api/v1/rides/" + created.get("rideId").asString() + "/board";
		assertError(as(owner, post(boardUri).contentType(MediaType.APPLICATION_JSON)
			.content("{\"method\":\"NFC\",\"deviceLocation\":null}")), 400, "VALIDATION_ERROR");
		JsonNode boarded = json.readTree(as(owner, post(boardUri).contentType(MediaType.APPLICATION_JSON)
			.content("{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null,\"verificationResult\":\"CONFIRMED\","
					+ "\"vehicleId\":\"" + uncertainVehicle + "\"}"))
			.getResponse().getContentAsString());
		assertThat(boarded.at("/verification/result").asString()).isEqualTo("UNCERTAIN");
		assertThat(boarded.get("vehicle").isNull()).isTrue();
	}

	@Test
	void ratingBeforeCompletionConflicts() throws Exception {
		String owner = token(registerFrom(client));
		String ride = boardedDemoRide(owner);

		assertError(as(owner, post("/api/v1/rides/" + ride + "/rating").contentType(MediaType.APPLICATION_JSON)
			.content("{\"score\":5,\"reasonCodes\":[],\"otherText\":null}")), 409, "CONFLICT");
	}

	// 비밀값 노출 -------------------------------------------------------------------------

	@Test
	void publicEndpointsAndErrorsDoNotLeakInternals() throws Exception {
		assertThat(mvc.perform(get("/health")).andReturn().getResponse().getContentAsString())
			.isEqualTo("{\"groups\":[\"liveness\",\"readiness\"],\"status\":\"UP\"}");
		for (String path : new String[] { "/env", "/actuator", "/actuator/env", "/actuator/configprops",
				"/actuator/heapdump", "/health/db" }) {
			int status = mvc.perform(get(path)).andReturn().getResponse().getStatus();
			assertThat(status).as(path).isIn(401, 404);
		}
		String token = token(registerFrom(client));
		for (MvcResult result : new MvcResult[] { as(token, delete("/api/v1/stops")), as(token, get("/api/v1/nope")),
				as(token, post("/api/v1/rides").header("Idempotency-Key", "not-a-uuid")
					.contentType(MediaType.APPLICATION_JSON).content("{")) }) {
			String raw = result.getResponse().getContentAsString();
			assertThat(raw).as(raw).doesNotContain("Exception").doesNotContain("trace").doesNotContain("at io.github")
				.doesNotContain("jdbc").doesNotContain("SQL");
		}
	}

	@Test
	void tokensAndPushTokensNeverAppearInLogs(CapturedOutput output) throws Exception {
		String token = token(registerFrom(client));
		as(token, get("/api/v1/rides/active"));
		as(token, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/installations/me/push-token")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"expoPushToken\":\"ExponentPushToken[secret-push-61]\",\"platform\":\"IOS\"}"));
		mvc.perform(get("/api/v1/rides/active").header(HttpHeaders.AUTHORIZATION, "Bearer " + "B".repeat(43)));

		assertThat(output.getAll()).doesNotContain(token).doesNotContain("secret-push-61").doesNotContain("B".repeat(43));
	}

	// 도움 함수 -------------------------------------------------------------------------

	private String boardedDemoRide(String owner) throws Exception {
		long[] stops = demoOccurrences();
		long confirmed = jdbc.sql("SELECT id FROM jinjubus.vehicle WHERE source_mode = 'DEMO' AND vehicle_no = 'DEMO-V1'")
			.query(Long.class).single();
		String body = json.writeValueAsString(Map.of("boardingRouteStopId", Long.toString(stops[0]),
				"destinationRouteStopId", Long.toString(stops[2]), "candidateVehicleId", Long.toString(confirmed)));
		MvcResult created = as(owner, post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON).content(body));
		assertThat(created.getResponse().getStatus()).as(created.getResponse().getContentAsString()).isEqualTo(201);
		String ride = json.readTree(created.getResponse().getContentAsString()).get("rideId").asString();
		as(owner, post("/api/v1/rides/" + ride + "/board").contentType(MediaType.APPLICATION_JSON)
			.content("{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}"));
		return ride;
	}

	/** 시연100 방향 0: 시연 대학 앞(1) → 시연 시장(2) → 시연 역(3). */
	private long[] demoOccurrences() {
		return jdbc.sql("""
				SELECT rs.id FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_mode = 'DEMO' AND r.source_route_id = 'DEMO-R1' AND rs.direction = '0'
				ORDER BY rs.stop_sequence""").query(Long.class).list().stream().mapToLong(Long::longValue).toArray();
	}

	private long demoStop() {
		return jdbc.sql("SELECT id FROM jinjubus.stop WHERE source_mode = 'DEMO' AND source_stop_id = 'DEMO-S1'")
			.query(Long.class).single();
	}

	private MvcResult registerFrom(String address) throws Exception {
		return mvc.perform(post("/api/v1/installations").with(request -> {
			request.setRemoteAddr(address);
			return request;
		})).andReturn();
	}

	private String token(MvcResult registration) throws Exception {
		assertThat(registration.getResponse().getStatus()).isEqualTo(201);
		return json.readTree(registration.getResponse().getContentAsString()).get("token").asString();
	}

	private MvcResult as(String token, MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
	}

	private void assertError(MvcResult result, int status, String code) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(json.readTree(raw).get("code").asString()).isEqualTo(code);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
	}
}
