package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.SourceArrival;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-45 조회 API. 실제 DB(빈 PostgreSQL + migration)에 계약 fixture 수준의 노선·정류장을 넣고,
 * 실시간 원천은 고정 응답(stub)으로 바꿔 정상·빈값·불확실·지연·오래된 데이터·잘못된 입력을 확인한다.
 * 모든 성공·오류 응답은 contracts/openapi.yaml 스키마와 대조한다. 각 테스트는 롤백된다.
 *
 * 시험 데이터(LIVE로 표시했지만 실제 원천 값이 아닌 계약 fixture):
 * 노선 R1(100) 방향 0 = 1:가좌 북쪽(A) → 2:중앙(C) → 3:역(D) → 4:가좌 북쪽(A, 재방문),
 * 노선 R1 방향 1 = 1:가좌 남쪽(B, A와 같은 이름 반대편) → 2:중앙(C),
 * 노선 R2(200) 방향 0 = 1:가좌 북쪽(A) → 2:역(D). 좌표 없는 정류장(E)과 DEMO 정류장(Z)도 있다.
 */
@SpringBootTest(properties = { "jinjubus.data.source-mode=LIVE", "jinjubus.data.stale-after=PT2M" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, TransitApiTests.Stubs.class })
@Transactional
class TransitApiTests {

	static final Instant NOW = Instant.parse("2026-10-12T00:00:00Z");

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private static OpenApiDocument contract;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private StubArrivalSource source;

	private final JsonMapper json = JsonMapper.builder().build();

	private String token;

	private long stopA;

	private long stopB;

	private long stopC;

	private long stopD;

	private long stopDemo;

	private long r1;

	private long r2;

	private long demoRoute;

	/** R1 방향 0의 occurrence: [0]=A(1), [1]=C(2), [2]=D(3), [3]=A(4) */
	private long[] r1Out;

	private long r1InB;

	private long r2OutA;

	private long v1;

	private long v2;

	private long v3;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void seed() throws Exception {
		source.behavior = stopId -> snapshot(30, List.of());
		token = register();

		stopA = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude) VALUES ('LIVE', 'T-A', '가좌 정류장', 35.15350, 128.09850) RETURNING id");
		stopB = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude) VALUES ('LIVE', 'T-B', '가좌 정류장', 35.15320, 128.09860) RETURNING id");
		stopC = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude) VALUES ('LIVE', 'T-C', '중앙 가좌시장', 35.16000, 128.10000) RETURNING id");
		stopD = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude) VALUES ('LIVE', 'T-D', '시험역', 35.18000, 128.12000) RETURNING id");
		id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'T-E', '좌표없는 가좌') RETURNING id");
		id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'T-P', '100%_할인') RETURNING id");
		stopDemo = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude) VALUES ('DEMO', 'T-Z', '가좌 정류장', 35.15350, 128.09850) RETURNING id");

		r1 = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'T-R1', '100') RETURNING id");
		r2 = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'T-R2', '200') RETURNING id");
		demoRoute = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('DEMO', 'T-R1', '100') RETURNING id");
		r1Out = new long[] { routeStop(r1, "0", 1, stopA), routeStop(r1, "0", 2, stopC), routeStop(r1, "0", 3, stopD),
				routeStop(r1, "0", 4, stopA) };
		r1InB = routeStop(r1, "1", 1, stopB);
		routeStop(r1, "1", 2, stopC);
		r2OutA = routeStop(r2, "0", 1, stopA);
		routeStop(r2, "0", 2, stopD);
		routeStop(demoRoute, "0", 1, stopDemo);

		v1 = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', 'T-V1') RETURNING id");
		v2 = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', 'T-V2') RETURNING id");
		v3 = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', 'T-V3') RETURNING id");
	}

	// 정류장 검색 ------------------------------------------------------------

	@Test
	void searchPutsExactNameFirstAndHidesDemoStops() throws Exception {
		JsonNode body = ok("/api/v1/stops?query={q}", "StopList", " 가좌 정류장 ");

		assertThat(body.get("sourceMode").asString()).isEqualTo("LIVE");
		assertThat(ids(body.get("items"), "stopId")).containsExactly(s(stopA), s(stopB));
		assertThat(body.at("/items/0/distanceM").isNull()).isTrue();
		assertThat(body.at("/items/0/location/lat").asDouble()).isEqualTo(35.1535);
	}

	@Test
	void searchMatchesPartOfNameAndKeepsNullLocation() throws Exception {
		JsonNode body = ok("/api/v1/stops?query=가좌", "StopList");

		// 완전 일치 없음 → 앞부분 일치(가좌 정류장 ×2) → 나머지(이름순)
		assertThat(ids(body.get("items"), "name")).containsExactly("가좌 정류장", "가좌 정류장", "좌표없는 가좌", "중앙 가좌시장");
		assertThat(body.at("/items/2/location").isNull()).isTrue();
	}

	@Test
	void searchTreatsWildcardsAsText() throws Exception {
		assertThat(ok("/api/v1/stops?query={q}", "StopList", "%").get("items")).hasSize(1);
		assertThat(ok("/api/v1/stops?query={q}", "StopList", "_").get("items")).hasSize(1);
	}

	@Test
	void searchWithNoMatchIsEmptyNotError() throws Exception {
		JsonNode body = ok("/api/v1/stops?query=없는정류장", "StopList");

		assertThat(body.get("items")).isEmpty();
	}

	@Test
	void searchLimitIsApplied() throws Exception {
		assertThat(ok("/api/v1/stops?query=가좌&limit=1", "StopList").get("items")).hasSize(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api/v1/stops", "/api/v1/stops?query=", "/api/v1/stops?query=가좌&limit=0",
			"/api/v1/stops?query=가좌&limit=51", "/api/v1/stops?query=가좌&limit=abc",
			"/api/v1/stops?query=1234567890123456789012345678901" })
	void invalidSearchIsValidationError(String uri) throws Exception {
		validationError(uri);
	}

	@Test
	void blankSearchIsValidationError() throws Exception {
		validationError("/api/v1/stops?query={q}", "   ");
	}

	// 근처 정류장 ------------------------------------------------------------

	@Test
	void nearbyIsSortedByDistanceWithinRadius() throws Exception {
		JsonNode body = ok("/api/v1/stops/nearby?lat=35.15340&lng=128.09852", "StopList");

		// A(약 11m)·B(약 21m)만 기본 500m 안. 좌표 없는 정류장·DEMO 정류장은 없음.
		assertThat(ids(body.get("items"), "stopId")).containsExactly(s(stopA), s(stopB));
		int first = body.at("/items/0/distanceM").asInt();
		int second = body.at("/items/1/distanceM").asInt();
		assertThat(first).isBetween(5, 20);
		assertThat(second).isGreaterThan(first).isLessThan(40);
	}

	@Test
	void nearbyRadiusAndLimitAreApplied() throws Exception {
		// C는 A에서 약 800m
		assertThat(ids(ok("/api/v1/stops/nearby?lat=35.1535&lng=128.0985&radiusM=1000", "StopList").get("items"),
				"stopId")).containsExactly(s(stopA), s(stopB), s(stopC));
		assertThat(ok("/api/v1/stops/nearby?lat=35.1535&lng=128.0985&radiusM=1000&limit=2", "StopList").get("items"))
			.hasSize(2);
	}

	@Test
	void nearbyOutsideServiceAreaIsEmpty() throws Exception {
		assertThat(ok("/api/v1/stops/nearby?lat=37.5665&lng=126.9780", "StopList").get("items")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api/v1/stops/nearby?lng=128.0", "/api/v1/stops/nearby?lat=91&lng=128.0",
			"/api/v1/stops/nearby?lat=35&lng=181", "/api/v1/stops/nearby?lat=abc&lng=128.0",
			"/api/v1/stops/nearby?lat=NaN&lng=128.0", "/api/v1/stops/nearby?lat=35&lng=128&radiusM=49",
			"/api/v1/stops/nearby?lat=35&lng=128&radiusM=1001" })
	void invalidNearbyIsValidationError(String uri) throws Exception {
		validationError(uri);
	}

	// 노선 경유 정류장 -------------------------------------------------------

	@Test
	void routeStopsKeepSequenceAndSeparateRevisits() throws Exception {
		JsonNode body = ok("/api/v1/routes/" + r1 + "/stops?direction=0", "RouteStops");

		assertThat(body.get("routeNo").asString()).isEqualTo("100");
		assertThat(body.get("direction").get("code").asString()).isEqualTo("0");
		assertThat(body.get("direction").get("label").isNull()).isTrue();
		assertThat(ids(body.get("stops"), "routeStopId")).containsExactly(s(r1Out[0]), s(r1Out[1]), s(r1Out[2]),
				s(r1Out[3]));
		assertThat(ids(body.get("stops"), "stopId")).containsExactly(s(stopA), s(stopC), s(stopD), s(stopA));
		assertThat(body.at("/stops/3/sequence").asInt()).isEqualTo(4);
	}

	@Test
	void oppositeSideOfSameNameIsAnotherDirection() throws Exception {
		JsonNode body = ok("/api/v1/routes/" + r1 + "/stops?direction=1", "RouteStops");

		assertThat(ids(body.get("stops"), "stopId")).containsExactly(s(stopB), s(stopC));
	}

	@Test
	void unknownRouteOrDirectionIsNotFound() throws Exception {
		notFound("/api/v1/routes/" + r1 + "/stops?direction=9");
		notFound("/api/v1/routes/999999/stops?direction=0");
		notFound("/api/v1/routes/abc/stops?direction=0");
		// LIVE 서버에서 DEMO 노선은 보이지 않는다.
		notFound("/api/v1/routes/" + demoRoute + "/stops?direction=0");
	}

	@Test
	void routeStopsRequireDirection() throws Exception {
		validationError("/api/v1/routes/" + r1 + "/stops");
	}

	// 도착 예정 ----------------------------------------------------------------

	@Test
	void arrivalsAreGroupedByRouteDirectionAndSortedByEta() throws Exception {
		publicRatings(v1, r1, 5, 4);
		source.behavior = stop -> snapshot(30, List.of(
				arrival("T-R1", "0", 1, 300, 5, "T-V1", VehicleMatch.CONFIRMED),
				arrival("T-R2", "0", null, 120, 2, "T-V2", VehicleMatch.UNCERTAIN),
				arrival("T-R1", "0", null, null, 9, null, VehicleMatch.UNCERTAIN),
				arrival("T-UNSUPPORTED", "0", null, 60, 1, null, VehicleMatch.UNCERTAIN),
				arrival("T-R1", "Z", null, 30, 1, null, VehicleMatch.UNMATCHED)));

		JsonNode body = ok("/api/v1/stops/" + stopA + "/arrivals", "StopArrivals");

		assertThat(body.at("/stop/stopId").asString()).isEqualTo(s(stopA));
		assertThat(body.at("/meta/sourceMode").asString()).isEqualTo("LIVE");
		assertThat(body.at("/meta/freshnessState").asString()).isEqualTo("FRESH");
		assertThat(body.at("/meta/observedAt").asString()).isEqualTo("2026-10-12T08:59:30+09:00");
		assertThat(body.at("/meta/fetchedAt").asString()).isEqualTo("2026-10-12T09:00:00+09:00");
		assertThat(strings(body.at("/meta/notices"))).containsExactly("VEHICLE_UNCERTAIN");

		JsonNode arrivals = body.get("arrivals");
		// 미지원 노선은 빠진다. 묶음의 가장 빠른 ETA 순: R1 방향 미확인(30) → R2 방향0(120) → R1 방향0(300, null)
		assertThat(arrivals).hasSize(4);
		assertThat(ids(arrivals, "routeId")).containsExactly(s(r1), s(r2), s(r1), s(r1));

		JsonNode unknownDirection = arrivals.get(0);
		assertThat(unknownDirection.get("direction").isNull()).as("DB에 없는 방향 값은 확인된 방향이 아님").isTrue();
		assertThat(unknownDirection.get("boardingRouteStopId").isNull()).isTrue();
		assertThat(unknownDirection.get("vehicleMatch").asString()).isEqualTo("UNMATCHED");

		JsonNode r2Arrival = arrivals.get(1);
		assertThat(r2Arrival.get("boardingRouteStopId").asString()).isEqualTo(s(r2OutA));
		assertThat(r2Arrival.get("vehicle").get("vehicleId").asString()).isEqualTo(s(v2));
		assertThat(r2Arrival.get("ratingSummary").isNull()).as("불확실 차량은 평가 요약 없음").isTrue();

		JsonNode confirmed = arrivals.get(2);
		assertThat(confirmed.get("etaSeconds").asInt()).isEqualTo(300);
		assertThat(confirmed.get("boardingRouteStopId").asString()).as("원천이 알려준 첫 occurrence").isEqualTo(s(r1Out[0]));
		assertThat(confirmed.get("vehicleMatch").asString()).isEqualTo("CONFIRMED");
		assertThat(confirmed.at("/ratingSummary/displayState").asString()).isEqualTo("PUBLISHED");
		assertThat(confirmed.at("/ratingSummary/score").decimalValue()).isEqualByComparingTo("4.0");

		JsonNode ambiguous = arrivals.get(3);
		assertThat(ambiguous.get("etaSeconds").isNull()).isTrue();
		assertThat(ambiguous.get("direction").get("code").asString()).isEqualTo("0");
		assertThat(ambiguous.get("boardingRouteStopId").isNull()).as("같은 정류장을 두 번 지나면 임의로 고르지 않음").isTrue();
	}

	@Test
	void sameNameOppositeStopGivesItsOwnDirectionOccurrence() throws Exception {
		source.behavior = stop -> snapshot(30, List.of(arrival("T-R1", "1", null, 200, 3, null, VehicleMatch.UNCERTAIN),
				arrival("T-R1", "0", null, 100, 3, null, VehicleMatch.UNCERTAIN)));

		JsonNode arrivals = ok("/api/v1/stops/" + stopB + "/arrivals", "StopArrivals").get("arrivals");

		// B는 R1 방향 1에만 있다. 방향 0 후보는 방향은 확인돼도 이 정류장의 탑승 위치가 없다.
		assertThat(arrivals.get(0).get("boardingRouteStopId").isNull()).isTrue();
		assertThat(arrivals.get(1).get("boardingRouteStopId").asString()).isEqualTo(s(r1InB));
	}

	@Test
	void confirmedVehicleWithoutRecordIsCreatedForLive() throws Exception {
		source.behavior = stop -> snapshot(30,
				List.of(arrival("T-R1", "0", 4, 100, 1, "NOT-IN-DB", VehicleMatch.CONFIRMED)));

		JsonNode arrival = ok("/api/v1/stops/" + stopA + "/arrivals", "StopArrivals").at("/arrivals/0");

		assertThat(arrival.get("boardingRouteStopId").asString()).isEqualTo(s(r1Out[3]));
		// LIVE는 vhno로 확정하고 차량 레코드를 만들어 내려준다(사용자 결정).
		assertThat(arrival.at("/vehicle/vehicleNo").asString()).isEqualTo("NOT-IN-DB");
		assertThat(arrival.get("vehicleMatch").asString()).isEqualTo("CONFIRMED");
		assertThat(arrival.at("/ratingSummary/displayState").asString()).isEqualTo("NO_RATINGS");
	}

	@Test
	void confirmedVehicleWithFewRatingsHasNoScore() throws Exception {
		publicRatings(v1, r1, 4, 5);
		source.behavior = stop -> snapshot(30, List.of(arrival("T-R1", "0", 1, 100, 1, "T-V1", VehicleMatch.CONFIRMED)));

		JsonNode summary = ok("/api/v1/stops/" + stopA + "/arrivals", "StopArrivals").at("/arrivals/0/ratingSummary");

		assertThat(summary.get("displayState").asString()).isEqualTo("INSUFFICIENT");
		assertThat(summary.get("publicCount").asInt()).isEqualTo(4);
		assertThat(summary.get("score").isNull()).isTrue();
	}

	@Test
	void emptyServiceIsEmptyArrivals() throws Exception {
		JsonNode body = ok("/api/v1/stops/" + stopD + "/arrivals", "StopArrivals");

		assertThat(body.get("arrivals")).isEmpty();
		assertThat(body.at("/meta/notices")).isEmpty();
		assertThat(body.at("/meta/freshnessState").asString()).isEqualTo("FRESH");
	}

	@Test
	void oldObservationIsStaleNotError() throws Exception {
		source.behavior = stop -> snapshot(600, List.of(arrival("T-R1", "0", 1, 100, 1, null, VehicleMatch.UNCERTAIN)));

		JsonNode meta = ok("/api/v1/stops/" + stopA + "/arrivals", "StopArrivals").get("meta");

		assertThat(meta.get("freshnessState").asString()).isEqualTo("STALE");
		assertThat(strings(meta.get("notices"))).containsExactly("STALE_DATA", "VEHICLE_UNCERTAIN");
	}

	@Test
	void missingObservationTimeIsUnknownAndNotFilledIn() throws Exception {
		source.behavior = stop -> snapshot(null, List.of());

		JsonNode meta = ok("/api/v1/stops/" + stopA + "/arrivals", "StopArrivals").get("meta");

		assertThat(meta.get("freshnessState").asString()).isEqualTo("UNKNOWN");
		assertThat(meta.get("observedAt").isNull()).isTrue();
	}

	@Test
	void negativeSourceValuesAreNotPassedThrough() throws Exception {
		source.behavior = stop -> snapshot(30, List.of(arrival("T-R1", "0", 1, -5, -1, null, VehicleMatch.UNCERTAIN)));

		JsonNode arrival = ok("/api/v1/stops/" + stopA + "/arrivals", "StopArrivals").at("/arrivals/0");

		assertThat(arrival.get("etaSeconds").isNull()).isTrue();
		assertThat(arrival.get("remainingStops").isNull()).isTrue();
	}

	@Test
	void upstreamTimeoutIs504() throws Exception {
		source.behavior = stop -> {
			throw new ArrivalSourceException(ArrivalSourceException.Kind.TIMEOUT, "timeout");
		};

		MvcResult result = perform(get("/api/v1/stops/" + stopA + "/arrivals"));

		assertError(result, 504, "UPSTREAM_TIMEOUT");
	}

	@Test
	void upstreamRateLimitIs429WithRetryAfter() throws Exception {
		source.behavior = stop -> {
			throw new ArrivalSourceException(ArrivalSourceException.Kind.RATE_LIMITED, "quota", 30);
		};

		MvcResult result = perform(get("/api/v1/stops/" + stopA + "/arrivals"));

		assertError(result, 429, "RATE_LIMITED");
		assertThat(result.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("30");
	}

	@Test
	void unknownStopIsNotFound() throws Exception {
		notFound("/api/v1/stops/999999/arrivals");
		notFound("/api/v1/stops/abc/arrivals");
		notFound("/api/v1/stops/" + stopDemo + "/arrivals");
	}

	@Test
	void readApisRequireInstallationToken() throws Exception {
		for (String uri : List.of("/api/v1/stops?query=가좌", "/api/v1/stops/nearby?lat=35&lng=128",
				"/api/v1/stops/" + stopA + "/arrivals", "/api/v1/routes/" + r1 + "/stops?direction=0",
				"/api/v1/vehicles/" + v1 + "/rating-summary?routeId=" + r1)) {
			MvcResult result = mvc.perform(get(uri)).andReturn();
			assertError(result, 401, "UNAUTHORIZED");
		}
	}

	// 차량 평가 요약·상세 --------------------------------------------------------

	@Test
	void ratingSummaryDistinguishesZeroFourAndFive() throws Exception {
		publicRatings(v2, r1, 4, 3);
		publicRatings(v3, r1, 5, 3);

		JsonNode none = ok("/api/v1/vehicles/" + v1 + "/rating-summary?routeId=" + r1, "RatingSummary");
		JsonNode four = ok("/api/v1/vehicles/" + v2 + "/rating-summary?routeId=" + r1, "RatingSummary");
		JsonNode five = ok("/api/v1/vehicles/" + v3 + "/rating-summary?routeId=" + r1, "RatingSummary");

		assertThat(none.get("displayState").asString()).isEqualTo("NO_RATINGS");
		assertThat(none.get("score").isNull()).as("0건은 0점이 아님").isTrue();
		assertThat(four.get("displayState").asString()).isEqualTo("INSUFFICIENT");
		assertThat(four.get("publicCount").asInt()).isEqualTo(4);
		assertThat(four.get("score").isNull()).isTrue();
		assertThat(five.get("displayState").asString()).isEqualTo("PUBLISHED");
		assertThat(five.get("score").decimalValue()).isEqualByComparingTo("3.0");
		assertThat(five.get("minimumCount").asInt()).isEqualTo(5);
		assertThat(five.get("windowDays").asInt()).isEqualTo(30);
	}

	@Test
	void ratingScoreIsWeightedByRecency() throws Exception {
		for (int i = 0; i < 4; i++) {
			publicRating(v1, r1, 5, 0, null);
		}
		// 7일(반감기 1번) 지난 1점은 가중치 0.5 → (5×4 + 1×0.5) / 4.5 = 4.555… → 4.6. 단순 평균이면 4.2
		publicRating(v1, r1, 1, 7, null);

		JsonNode summary = ok("/api/v1/vehicles/" + v1 + "/rating-summary?routeId=" + r1, "RatingSummary");

		assertThat(summary.get("score").decimalValue()).isEqualByComparingTo("4.6");
	}

	@Test
	void ratingSummaryExcludesOldPrivateDemoAndOtherRouteRatings() throws Exception {
		publicRatings(v1, r1, 4, 4);
		publicRating(v1, r1, 1, 31, null);
		rating(v1, r1, "LIVE", "UNCERTAIN", 1, 0, false, "VEHICLE_NOT_CONFIRMED", null);
		rating(v1, r1, "DEMO", "CONFIRMED", 1, 0, false, "DEMO_DATA", null);
		// 공개 자격 표시가 잘못 들어간 DEMO Ride도 LIVE 조건으로 한 번 더 거른다.
		rating(v1, r1, "DEMO", "CONFIRMED", 1, 0, true, null, null);
		publicRating(v1, r2, 1, 0, null);

		JsonNode summary = ok("/api/v1/vehicles/" + v1 + "/rating-summary?routeId=" + r1, "RatingSummary");

		assertThat(summary.get("publicCount").asInt()).isEqualTo(4);
		assertThat(summary.get("displayState").asString()).isEqualTo("INSUFFICIENT");
	}

	@Test
	void ratingDetailCountsReasonsButNeverReturnsOtherText() throws Exception {
		publicRatings(v1, r1, 3, 5);
		publicRating(v1, r1, 2, 1, "비공개 메모 내용");
		publicRating(v1, r1, 1, 2, "다른 비공개 메모");

		MvcResult result = perform(get("/api/v1/vehicles/" + v1 + "/ratings?routeId=" + r1));
		String raw = result.getResponse().getContentAsString();

		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		assertThat(contract.validateComponent("RatingDetail", raw)).isEmpty();
		JsonNode body = json.readTree(raw);
		assertThat(body.at("/summary/displayState").asString()).isEqualTo("PUBLISHED");
		assertThat(body.at("/reasonCounts/0/code").asString()).isEqualTo("OTHER");
		assertThat(body.at("/reasonCounts/0/label").asString()).isEqualTo("기타");
		assertThat(body.at("/reasonCounts/0/count").asInt()).isEqualTo(2);
		assertThat(raw).doesNotContain("비공개 메모");
	}

	@Test
	void ratingDetailHidesReasonsBelowMinimum() throws Exception {
		publicRating(v1, r1, 2, 1, "비공개 메모 내용");

		JsonNode body = ok("/api/v1/vehicles/" + v1 + "/ratings?routeId=" + r1, "RatingDetail");

		assertThat(body.at("/summary/displayState").asString()).isEqualTo("INSUFFICIENT");
		assertThat(body.get("reasonCounts")).isEmpty();
	}

	@Test
	void ratingSummaryNeedsKnownVehicleAndRoute() throws Exception {
		validationError("/api/v1/vehicles/" + v1 + "/rating-summary");
		notFound("/api/v1/vehicles/999999/rating-summary?routeId=" + r1);
		notFound("/api/v1/vehicles/" + v1 + "/rating-summary?routeId=999999");
		notFound("/api/v1/vehicles/" + v1 + "/ratings?routeId=" + demoRoute);
	}

	// helpers -----------------------------------------------------------------

	private JsonNode ok(String uri, String schema, Object... vars) throws Exception {
		MvcResult result = perform(get(uri, vars));
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as("%s → %s", uri, raw).isEqualTo(200);
		assertThat(contract.validateComponent(schema, raw)).as("%s 계약", uri).isEmpty();
		return json.readTree(raw);
	}

	private void validationError(String uri, Object... vars) throws Exception {
		MvcResult result = perform(get(uri, vars));
		assertError(result, 400, "VALIDATION_ERROR");
		assertThat(json.readTree(result.getResponse().getContentAsString()).get("fieldErrors")).hasSize(1);
	}

	private void notFound(String uri) throws Exception {
		assertError(perform(get(uri)), 404, "NOT_FOUND");
	}

	private void assertError(MvcResult result, int status, String code) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
		assertThat(json.readTree(raw).get("code").asString()).isEqualTo(code);
	}

	private MvcResult perform(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
	}

	private String register() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("token").asString();
	}

	private static ArrivalSnapshot snapshot(Integer observedSecondsAgo, List<SourceArrival> arrivals) {
		OffsetDateTime now = OffsetDateTime.ofInstant(NOW, SEOUL);
		return new ArrivalSnapshot(observedSecondsAgo == null ? null : now.minusSeconds(observedSecondsAgo), now,
				arrivals);
	}

	private static SourceArrival arrival(String route, String direction, Integer sequence, Integer eta,
			Integer remaining, String vehicleNo, VehicleMatch match) {
		return new SourceArrival(route, direction, sequence, eta, remaining, vehicleNo, match);
	}

	private void publicRatings(long vehicle, long route, int count, int score) {
		for (int i = 0; i < count; i++) {
			publicRating(vehicle, route, score, 0, null);
		}
	}

	private void publicRating(long vehicle, long route, int score, int daysAgo, String otherText) {
		rating(vehicle, route, "LIVE", "CONFIRMED", score, daysAgo, true, null, otherText);
	}

	/** 완료 Ride와 평가를 바로 넣는다(평가 저장 API는 MIN-53). */
	private void rating(long vehicle, long route, String mode, String verification, int score, int daysAgo,
			boolean eligible, String excludedReason, String otherText) {
		long[] stops = route == r1 ? new long[] { r1Out[0], r1Out[1] }
				: jdbc.sql("SELECT id FROM jinjubus.route_stop WHERE route_id = :r ORDER BY stop_sequence LIMIT 2")
					.param("r", route).query(Long.class).list().stream().mapToLong(Long::longValue).toArray();
		String direction = jdbc.sql("SELECT direction FROM jinjubus.route_stop WHERE id = :id").param("id", stops[0])
			.query(String.class).single();
		OffsetDateTime at = OffsetDateTime.ofInstant(NOW, SEOUL).minusDays(daysAgo);
		var installation = jdbc.sql("INSERT INTO jinjubus.installation (token_hash) VALUES (sha256(gen_random_uuid()::text::bytea)) RETURNING id")
			.query(java.util.UUID.class).single();
		var ride = jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, vehicle_id, status,
					verification_method, verification_result, boarded_at, ended_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), :mode, :route, :direction, :b, :d, :vehicle, 'COMPLETED',
					'USER_CONFIRM', :verification, :at, :at)
				RETURNING id
				""").param("inst", installation).param("mode", mode).param("route", route).param("direction", direction)
			.param("b", stops[0]).param("d", stops[1]).param("vehicle", vehicle).param("verification", verification)
			.param("at", at).query(java.util.UUID.class).single();
		long rating = jdbc.sql("""
				INSERT INTO jinjubus.rating (ride_id, score, other_text, public_eligible, excluded_reason, created_at)
				VALUES (:ride, :score, :text, :eligible, :excluded, :at) RETURNING id
				""").param("ride", ride).param("score", score).param("text", otherText).param("eligible", eligible)
			.param("excluded", excludedReason).param("at", at).query(Long.class).single();
		if (otherText != null) {
			jdbc.sql("INSERT INTO jinjubus.rating_reason_selection (rating_id, reason_code) VALUES (:r, 'OTHER')")
				.param("r", rating).update();
		}
	}

	private long routeStop(long route, String direction, int sequence, long stop) {
		return jdbc.sql("""
				INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id)
				VALUES (:route, :direction, :sequence, :stop) RETURNING id
				""").param("route", route).param("direction", direction).param("sequence", sequence)
			.param("stop", stop).query(Long.class).single();
	}

	private long id(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private static String s(long id) {
		return Long.toString(id);
	}

	private static List<String> ids(JsonNode array, String field) {
		List<String> values = new ArrayList<>();
		array.forEach(item -> values.add(item.get(field).asString()));
		return values;
	}

	private static List<String> strings(JsonNode array) {
		List<String> values = new ArrayList<>();
		array.forEach(item -> values.add(item.asString()));
		return values;
	}

	static class StubArrivalSource implements ArrivalSource {

		volatile Function<String, ArrivalSnapshot> behavior = stop -> snapshot(30, List.of());

		@Override
		public ArrivalSnapshot fetch(SourceMode mode, String sourceStopId) {
			return behavior.apply(sourceStopId);
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Stubs {

		@Bean
		@Primary
		StubArrivalSource stubArrivalSource() {
			return new StubArrivalSource();
		}

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(NOW, SEOUL);
		}
	}
}
