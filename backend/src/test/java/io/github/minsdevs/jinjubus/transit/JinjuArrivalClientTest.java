package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException.Kind;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.SourceArrival;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-57 진주 도착 원천. Data가 저장한 실제 공개 응답(data/fixtures, 키 제거본)을 그대로 재생하고, 로컬 HTTP 서버로
 * 실제 요청·시간 초과·오류 경로를 확인한다. 공공 API는 호출하지 않는다.
 */
class JinjuArrivalClientTest {

	private static final Path FIXTURES = Path.of("..", "data", "fixtures");

	private static final OffsetDateTime FETCHED = OffsetDateTime.parse("2026-10-20T22:00:00+09:00");

	private final JsonMapper json = JsonMapper.builder().build();

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-20T13:00:00Z"), ZoneId.of("Asia/Seoul"));

	private HttpServer server;

	private final AtomicInteger requests = new AtomicInteger();

	private final AtomicReference<String> lastQuery = new AtomicReference<>();

	private volatile Responder responder;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/getBstaArrival", exchange -> {
			requests.incrementAndGet();
			lastQuery.set(exchange.getRequestURI().getRawQuery());
			Reply reply = responder.reply();
			if (reply.delayMillis() > 0) {
				sleep(reply.delayMillis());
			}
			byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
			if (reply.retryAfter() != null) {
				exchange.getResponseHeaders().add("Retry-After", reply.retryAfter());
			}
			exchange.sendResponseHeaders(reply.status(), body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
			catch (IOException ex) {
				// 시간 초과 시험에서는 클라이언트가 먼저 끊는다.
			}
		});
		server.start();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	// 저장된 실제 응답 재생 -------------------------------------------------------------

	@Test
	void recordedArrivalKeepsSourceValuesAndConfirmsByVehicleNumber() throws Exception {
		ArrivalSnapshot snapshot = client().parse("35005", 200, recorded("min39-jinju-arrival-35005.json"), null,
				FETCHED);

		assertThat(snapshot.observedAt()).as("timestamp(응답일시, KST)를 관측 시각으로 옮김")
			.isEqualTo(OffsetDateTime.parse("2026-10-07T17:17:07+09:00"));
		assertThat(snapshot.fetchedAt()).isEqualTo(FETCHED);
		assertThat(snapshot.arrivals()).hasSize(18);
		SourceArrival first = snapshot.arrivals().get(0);
		assertThat(first.sourceRouteId()).isEqualTo("JINJU:route:120:0");
		assertThat(first.vehicleNo()).isEqualTo("5447");
		assertThat(first.remainingStops()).isEqualTo(3);
		assertThat(first.etaSeconds()).as("resdlTime을 남은 초로 옮김(실측 근거)").isEqualTo(228);
		assertThat(first.direction()).as("drctNm↔정적 방향 대응 미확인").isNull();
		assertThat(first.stopSequence()).isNull();
		assertThat(snapshot.arrivals()).as("vhno가 있으면 확정").allSatisfy(a -> assertThat(a.vehicleMatch()).isEqualTo(VehicleMatch.CONFIRMED));
	}

	@Test
	void recordedNearbyCandidatesConfirmByVehicleNumber() throws Exception {
		// 진주남중학교 앞뒤 130/5422·132/5661(MIN-48 동시 관찰 원본). 차량번호가 있으면 각각 확정한다.
		ArrivalSnapshot snapshot = client().parse("20013", 200,
				recorded("min48-20261017-172143-namjung/008-arrival-20013.json"), null, FETCHED);

		List<SourceArrival> near = snapshot.arrivals().stream().filter(a -> List.of("5422", "5661").contains(a.vehicleNo()))
			.toList();
		assertThat(near).extracting(SourceArrival::sourceRouteId)
			.containsExactly("JINJU:route:130:0", "JINJU:route:132:0");
		assertThat(near).allSatisfy(a -> {
			assertThat(a.vehicleMatch()).isEqualTo(VehicleMatch.CONFIRMED);
			assertThat(a.remainingStops()).isZero();
			assertThat(a.etaSeconds()).isEqualTo(85);
		});
		assertThat(snapshot.arrivals()).extracting(SourceArrival::sourceRouteId).contains("JINJU:route:140-1:0");
	}

	@Test
	void recordedExplicitNoDataIsEmptyNotFailure() throws Exception {
		ArrivalSnapshot snapshot = client().parse("35005", 200,
				recorded("min56-20261015-preflight/probe-check/001-location-130-1.json"), null, FETCHED);

		assertThat(snapshot.arrivals()).as("빈 응답을 도착 0분·다른 차량으로 채우지 않음").isEmpty();
		assertThat(snapshot.observedAt()).isNull();
	}

	@Test
	void recordedGatewayErrorIsUnavailable() {
		assertKind(() -> client().parse("35005", 400, "{\"errMsg\":\"NO_OPENAPI_SERVICE_ERROR\"}", null, FETCHED),
				Kind.UNAVAILABLE);
	}

	// 형식 오류·경계 ---------------------------------------------------------------------

	@Test
	void unknownResultCodesAndUnparseableBodiesAreUnavailable() {
		for (String body : List.of("{\"resultCode\":\"99\",\"resultMsg\":\"SERVICE ERROR\"}",
				"{\"resultCode\":\"100\",\"resultMsg\":\"[102] 다른 오류\"}", "<OpenAPI_ServiceResponse/>", "", "[]",
				"{\"resultCode\":\"200\",\"bstaArrival\":\"x\"}")) {
			assertKind(() -> client().parse("35005", 200, body, null, FETCHED), Kind.UNAVAILABLE);
		}
	}

	@Test
	void singleObjectAndBadCountsAreHandledWithoutGuessing() {
		ArrivalSnapshot snapshot = client().parse("35005", 200, """
				{"resultCode":"200","resultMsg":"정상","bstaArrival":
				 {"routeNo":"110","suptNo":"0","vhno":" ","resdlBstaCnt":-1,"resdlTime":30}}""", null, FETCHED);

		SourceArrival only = snapshot.arrivals().get(0);
		assertThat(only.sourceRouteId()).isEqualTo("JINJU:route:110:0");
		assertThat(only.vehicleNo()).isNull();
		assertThat(only.remainingStops()).as("음수는 모름").isNull();
		assertThat(only.etaSeconds()).as("resdlTime 양수는 그대로").isEqualTo(30);

		ArrivalSnapshot noRoute = client().parse("35005", 200, """
				{"resultCode":"200","bstaArrival":[{"routeNo":"110","vhno":"5844","resdlBstaCnt":"4"}]}""", null,
				FETCHED);
		assertThat(noRoute.arrivals().get(0).sourceRouteId()).as("suptNo가 없으면 노선을 만들지 않음").isNull();
		assertThat(noRoute.arrivals().get(0).remainingStops()).isEqualTo(4);
	}

	@Test
	void rateLimitKeepsRetryAfter() {
		assertThatThrownBy(() -> client().parse("35005", 429, "", "17", FETCHED))
			.isInstanceOfSatisfying(ArrivalSourceException.class, ex -> {
				assertThat(ex.kind()).isEqualTo(Kind.RATE_LIMITED);
				assertThat(ex.retryAfterSeconds()).isEqualTo(17);
			});
	}

	// 실제 HTTP 경로 --------------------------------------------------------------------

	@Test
	void httpRequestUsesStopIdAndEncodedKey() throws Exception {
		String body = recorded("min39-jinju-arrival-35005.json");
		responder = () -> new Reply(200, body, 0, null);

		ArrivalSnapshot snapshot = client("k+e/y=").fetch("JINJU:stop:35005");

		assertThat(snapshot.arrivals()).hasSize(18);
		assertThat(snapshot.fetchedAt()).isEqualTo(OffsetDateTime.now(clock));
		assertThat(lastQuery.get()).contains("bstaSrvcId=35005").contains("serviceKey=k%2Be%2Fy%3D");
	}

	@Test
	void slowSourceTimesOutAndErrorsHideTheKey() {
		responder = () -> new Reply(200, "{}", 1500, null);

		assertThatThrownBy(() -> client("secret-key").fetch("JINJU:stop:35005"))
			.isInstanceOfSatisfying(ArrivalSourceException.class, ex -> {
				assertThat(ex.kind()).isEqualTo(Kind.TIMEOUT);
				assertThat(ex.getMessage()).doesNotContain("secret-key").doesNotContain("serviceKey");
			});
	}

	@Test
	void serverErrorIsUnavailable() {
		responder = () -> new Reply(503, "<html>busy</html>", 0, null);

		assertKind(() -> client("k").fetch("JINJU:stop:35005"), Kind.UNAVAILABLE);
	}

	@Test
	void missingKeyOrNonJinjuStopNeverCallsTheSource() {
		responder = () -> new Reply(200, "{}", 0, null);

		assertKind(() -> client(null).fetch("JINJU:stop:35005"), Kind.UNAVAILABLE);
		assertKind(() -> client(" ").fetch("JINJU:stop:35005"), Kind.UNAVAILABLE);
		assertKind(() -> client("k").fetch("DEMO-S1"), Kind.UNAVAILABLE);
		assertKind(() -> client("k").fetch("JINJU:stop:35005&x=1"), Kind.UNAVAILABLE);
		assertThat(requests).hasValue(0);
	}

	@Test
	void unreachableSourceIsUnavailable() {
		JinjuArrivalClient unreachable = new JinjuArrivalClient(
				new JinjuSourceProperties("http://127.0.0.1:9", "k", Duration.ofSeconds(1)), json, clock);

		assertThatThrownBy(() -> unreachable.fetch("JINJU:stop:35005")).isInstanceOf(ArrivalSourceException.class);
	}

	// 도움 함수 -------------------------------------------------------------------------

	private JinjuArrivalClient client() {
		return client("k");
	}

	private JinjuArrivalClient client(String key) {
		String base = "http://127.0.0.1:" + server.getAddress().getPort();
		return new JinjuArrivalClient(new JinjuSourceProperties(base, key, Duration.ofMillis(500)), json, clock);
	}

	/** Data 원본 envelope의 response 부분(원천이 보낸 본문)을 그대로 꺼낸다. */
	private String recorded(String file) throws Exception {
		return json.writeValueAsString(json.readTree(FIXTURES.resolve(file).toFile()).get("response"));
	}

	private static void assertKind(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, Kind kind) {
		assertThatThrownBy(call).isInstanceOfSatisfying(ArrivalSourceException.class,
				ex -> assertThat(ex.kind()).isEqualTo(kind));
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	interface Responder {

		Reply reply();
	}

	record Reply(int status, String body, long delayMillis, String retryAfter) {
	}
}
