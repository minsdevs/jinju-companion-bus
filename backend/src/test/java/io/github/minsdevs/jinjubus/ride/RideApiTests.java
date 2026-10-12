package io.github.minsdevs.jinjubus.ride;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import io.github.minsdevs.jinjubus.transit.ArrivalSource;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.SourceArrival;
import io.github.minsdevs.jinjubus.transit.SourceMode;
import io.github.minsdevs.jinjubus.transit.VehicleMatch;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-49 Ride 상태 전이·소유권·멱등·동시 요청·만료·GPS 보조 근거. 실제 DB를 쓰며, 동시 요청을 시험하려고
 * 트랜잭션 롤백 대신 테스트마다 새 원천 ID·새 설치로 데이터를 나눈다.
 *
 * 시험 설정(실제 운영값 아님): 선택 만료 10분, GPS 근거 50m·정확도 30m. 운영값은 MIN-43·MIN-48에서 정한다.
 * 노선 R 방향 0 = 1:S1 → 2:S2 → 3:S3 → 4:S4, 방향 1 = 1:S4 → 2:S1, 노선 R2 방향 0 = 1:S1 → 2:S3.
 * 원천(stub)은 S1에 R 방향 0의 차량 V를 CONFIRMED, 차량 W를 UNCERTAIN으로 알려준다.
 */
@SpringBootTest(properties = { "jinjubus.data.source-mode=LIVE", "jinjubus.ride.selection-expires-after=PT10M",
		"jinjubus.gps.evidence-max-distance-m=50", "jinjubus.gps.max-accuracy-m=30" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, RideApiTests.Stubs.class })
@ExtendWith(OutputCaptureExtension.class)
class RideApiTests {

	static final Instant START = Instant.parse("2026-10-13T00:00:00Z");

	static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private static OpenApiDocument contract;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private StubSource source;

	private final JsonMapper json = JsonMapper.builder().build();

	private String a;

	private String b;

	private long s1;

	private long[] out;

	private long in1;

	private long r2Dest;

	private long demoStop;

	private long vehicleV;

	private long vehicleW;

	private String u;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void seed() throws Exception {
		clock.set(START);
		u = UUID.randomUUID().toString().substring(0, 8);
		a = register();
		b = register();
		s1 = stop("S1", 35.15350, 128.09850);
		long s2 = stop("S2", 35.16000, 128.10000);
		long s3 = stop("S3", 35.17000, 128.11000);
		long s4 = stop("S4", 35.18000, 128.12000);
		long r = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'R-" + u + "', '100') RETURNING id");
		long r2 = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'R2-" + u + "', '200') RETURNING id");
		out = new long[] { routeStop(r, "0", 1, s1), routeStop(r, "0", 2, s2), routeStop(r, "0", 3, s3),
				routeStop(r, "0", 4, s4) };
		routeStop(r, "1", 1, s4);
		in1 = routeStop(r, "1", 2, s1);
		routeStop(r2, "0", 1, s1);
		r2Dest = routeStop(r2, "0", 2, s3);
		long demoRoute = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('DEMO', 'D-" + u + "', '9') RETURNING id");
		demoStop = routeStop(demoRoute, "0", 1, s1);
		vehicleV = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', 'V-" + u + "') RETURNING id");
		vehicleW = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('LIVE', 'W-" + u + "') RETURNING id");
		String route = "R-" + u;
		source.behavior = stop -> new ArrivalSnapshot(now().minusSeconds(10), now(), List.of(
				new SourceArrival(route, "0", null, 120, 2, "V-" + u, VehicleMatch.CONFIRMED),
				new SourceArrival(route, "0", null, 600, 6, "W-" + u, VehicleMatch.UNCERTAIN)));
	}

	// 선택(SELECTED) -----------------------------------------------------------

	@Test
	void createWithServerConfirmedCandidateKeepsVehicle() throws Exception {
		MvcResult result = create(a, UUID.randomUUID(), out[0], out[2], vehicleV);

		JsonNode ride = body(result, 201);
		assertThat(ride.get("status").asString()).isEqualTo("SELECTED");
		assertThat(ride.get("sourceMode").asString()).isEqualTo("LIVE");
		assertThat(ride.at("/boarding/routeStopId").asString()).isEqualTo(s(out[0]));
		assertThat(ride.at("/destination/sequence").asInt()).isEqualTo(3);
		assertThat(ride.at("/vehicle/vehicleId").asString()).isEqualTo(s(vehicleV));
		assertThat(ride.at("/verification/method").isNull()).isTrue();
		assertThat(ride.at("/verification/gpsEvidence").asString()).isEqualTo("NOT_CHECKED");
		assertThat(ride.at("/rating/canSubmit").asBoolean()).isFalse();
		assertThat(ride.at("/rating/publicEligible").isNull()).isTrue();
		assertThat(ride.get("createdAt").asString()).isEqualTo("2026-10-13T09:00:00+09:00");
		assertThat(ride.get("expiresAt").asString()).isEqualTo("2026-10-13T09:10:00+09:00");
	}

	@Test
	void userChosenVehicleIsNotTrustedUnlessSourceConfirmsIt() throws Exception {
		// 원천이 UNCERTAIN으로 알려준 차량, 원천에 없는 차량은 저장하지 않는다.
		JsonNode uncertain = body(create(a, UUID.randomUUID(), out[0], out[1], vehicleW), 201);
		assertThat(uncertain.get("vehicle").isNull()).isTrue();
		cancel(a, uncertain);

		JsonNode notListed = body(create(a, UUID.randomUUID(), out[0], out[1], 999999L), 201);
		assertThat(notListed.get("vehicle").isNull()).isTrue();
		cancel(a, notListed);

		// 같은 차량이어도 다른 노선(R2)의 탑승이면 후보가 아니다.
		JsonNode otherRoute = body(create(a, UUID.randomUUID(), routeStopOf("R2", 1), r2Dest, vehicleV), 201);
		assertThat(otherRoute.get("vehicle").isNull()).isTrue();
	}

	@Test
	void sourceFailureCreatesRideWithoutVehicle() throws Exception {
		source.behavior = stop -> {
			throw new ArrivalSourceException(ArrivalSourceException.Kind.TIMEOUT, "timeout");
		};

		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[1], vehicleV), 201);

		assertThat(ride.get("vehicle").isNull()).isTrue();
	}

	@Test
	void sameKeySameBodyReplaysAndDifferentBodyConflicts() throws Exception {
		UUID key = UUID.randomUUID();
		JsonNode first = body(create(a, key, out[0], out[2], vehicleV), 201);

		JsonNode replay = body(create(a, key, out[0], out[2], vehicleV), 200);
		assertThat(replay.get("rideId").asString()).isEqualTo(first.get("rideId").asString());

		error(create(a, key, out[0], out[3], vehicleV), 409);
		// 새 키로 또 고르면 진행 중 Ride가 있어 409
		error(create(a, UUID.randomUUID(), out[0], out[1], null), 409);
		assertThat(rideCount(a)).isEqualTo(1);
	}

	@Test
	void replayAfterRideEndedStillReturnsOriginal() throws Exception {
		UUID key = UUID.randomUUID();
		JsonNode first = body(create(a, key, out[0], out[2], null), 201);
		cancel(a, first);

		JsonNode replay = body(create(a, key, out[0], out[2], null), 200);

		assertThat(replay.get("rideId").asString()).isEqualTo(first.get("rideId").asString());
		assertThat(replay.get("status").asString()).isEqualTo("CANCELLED");
	}

	@Test
	void invalidSelectionsAreRejected() throws Exception {
		error(perform(post("/api/v1/rides").contentType(MediaType.APPLICATION_JSON)
			.content(createBody(out[0], out[1], null)), a), 400);
		error(perform(post("/api/v1/rides").header("Idempotency-Key", "not-a-uuid")
			.contentType(MediaType.APPLICATION_JSON).content(createBody(out[0], out[1], null)), a), 400);
		error(perform(post("/api/v1/rides").header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON).content("{\"destinationRouteStopId\":\"1\"}"), a), 400);
		// 탑승 정류장보다 앞·같은 정류장, 다른 방향, 다른 노선
		error(create(a, UUID.randomUUID(), out[2], out[1], null), 400);
		error(create(a, UUID.randomUUID(), out[1], out[1], null), 400);
		error(create(a, UUID.randomUUID(), out[0], in1, null), 400);
		error(create(a, UUID.randomUUID(), out[0], r2Dest, null), 400);
		// 없는 ID, LIVE 서버에서 DEMO 정류장
		error(create(a, UUID.randomUUID(), 999999999L, out[1], null), 404);
		error(create(a, UUID.randomUUID(), demoStop, out[1], null), 404);
		assertThat(rideCount(a)).isZero();
	}

	// 복구 ------------------------------------------------------------------

	@Test
	void activeRideIsRecoveredAfterAppRestart() throws Exception {
		JsonNode none = body(perform(get("/api/v1/rides/active"), a), 200);
		assertThat(none.get("ride").isNull()).isTrue();

		JsonNode created = body(create(a, UUID.randomUUID(), out[0], out[2], vehicleV), 201);
		JsonNode active = body(perform(get("/api/v1/rides/active"), a), 200);

		assertThat(active.get("ride").get("rideId").asString()).isEqualTo(created.get("rideId").asString());
		assertThat(contract.validateComponent("Ride", json.writeValueAsString(active.get("ride")))).isEmpty();
	}

	// 탑승 확인(RIDING) --------------------------------------------------------

	@Test
	void boardWithConfirmedVehicleAndNearbyGps() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);

		// S1에서 약 11m, 정확도 15m
		JsonNode riding = body(board(a, ride, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":35.1536,\"lng\":128.0985,\"accuracyM\":15}}"), 200);

		assertThat(riding.get("status").asString()).isEqualTo("RIDING");
		assertThat(riding.at("/verification/method").asString()).isEqualTo("USER_CONFIRM");
		assertThat(riding.at("/verification/result").asString()).isEqualTo("CONFIRMED");
		assertThat(riding.at("/verification/gpsEvidence").asString()).isEqualTo("SUPPORTS");
		assertThat(riding.get("boardedAt").asString()).isEqualTo("2026-10-13T09:00:00+09:00");
		assertThat(riding.get("progress").isNull()).as("진행 정보는 MIN-52 전이라 추측해 채우지 않음").isTrue();
		var stored = jdbc.sql("SELECT gps_distance_m, gps_accuracy_m FROM jinjubus.ride WHERE id = :id")
			.param("id", UUID.fromString(riding.get("rideId").asString())).query().singleRow();
		assertThat((Integer) stored.get("gps_distance_m")).isBetween(5, 20);
		assertThat(stored.get("gps_accuracy_m")).isEqualTo(15);
	}

	@Test
	void repeatedBoardIsIdempotent() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		JsonNode first = body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);
		clock.advance(Duration.ofMinutes(1));

		JsonNode again = body(board(a, ride, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":null}"), 200);

		assertThat(again.get("boardedAt").asString()).isEqualTo(first.get("boardedAt").asString());
		assertThat(again.at("/verification/gpsEvidence").asString()).isEqualTo("UNAVAILABLE");
	}

	@Test
	void gpsNeverConfirmsAndContradictionDowngrades() throws Exception {
		// 차량 미확인 + GPS 가까움 → UNCERTAIN(GPS만으로 확정하지 않음)
		JsonNode noVehicle = body(create(a, UUID.randomUUID(), out[0], out[3], null), 201);
		JsonNode near = body(board(a, noVehicle, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":35.1535,\"lng\":128.0985,\"accuracyM\":5}}"), 200);
		assertThat(near.at("/verification/result").asString()).isEqualTo("UNCERTAIN");
		assertThat(near.at("/verification/gpsEvidence").asString()).isEqualTo("SUPPORTS");
		cancel(a, near);

		// 차량 확인 + GPS 약 300m 밖 → CONTRADICTS, UNCERTAIN으로 낮춤
		JsonNode far = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		JsonNode contradicted = body(board(a, far, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":35.1562,\"lng\":128.0985,\"accuracyM\":10}}"), 200);
		assertThat(contradicted.at("/verification/gpsEvidence").asString()).isEqualTo("CONTRADICTS");
		assertThat(contradicted.at("/verification/result").asString()).isEqualTo("UNCERTAIN");
		cancel(a, contradicted);

		// 정확도가 기준보다 나쁘면 판정하지 않음
		JsonNode vague = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		JsonNode inconclusive = body(board(a, vague, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":35.1535,\"lng\":128.0985,\"accuracyM\":80}}"), 200);
		assertThat(inconclusive.at("/verification/gpsEvidence").asString()).isEqualTo("INCONCLUSIVE");
		assertThat(inconclusive.at("/verification/result").asString()).isEqualTo("CONFIRMED");
	}

	@Test
	void invalidBoardRequestsAreRejected() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);

		error(board(a, ride, "{}"), 400);
		error(board(a, ride, "{\"method\":\"NFC\"}"), 400);
		error(board(a, ride, "{\"method\":\"API_AUTO\"}"), 400);
		error(board(a, ride, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":91,\"lng\":128,\"accuracyM\":5}}"), 400);
		error(board(a, ride, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":35,\"lng\":128,\"accuracyM\":-1}}"), 400);
		assertThat(status(a, ride)).isEqualTo("SELECTED");
	}

	@Test
	void deviceCoordinatesAreNotLogged(CapturedOutput output) throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		board(a, ride, "{\"method\":\"USER_CONFIRM\",\"deviceLocation\":{\"lat\":35.15361234,\"lng\":128.09851234,\"accuracyM\":15}}");

		assertThat(output.getAll()).doesNotContain("35.15361234").doesNotContain("128.09851234");
	}

	// 하차·취소·만료 ------------------------------------------------------------

	@Test
	void completeIsOnceAndMakesRatingAvailable() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);
		clock.advance(Duration.ofMinutes(5));

		JsonNode completed = body(act(a, ride, "complete"), 200);
		clock.advance(Duration.ofMinutes(1));
		JsonNode again = body(act(a, ride, "complete"), 200);

		assertThat(completed.get("status").asString()).isEqualTo("COMPLETED");
		assertThat(completed.get("endedAt").asString()).isEqualTo("2026-10-13T09:05:00+09:00");
		assertThat(again.get("endedAt").asString()).isEqualTo(completed.get("endedAt").asString());
		assertThat(completed.at("/rating/canSubmit").asBoolean()).isTrue();
		assertThat(completed.at("/rating/publicEligible").asBoolean()).isTrue();
		assertThat(body(perform(get("/api/v1/rides/active"), a), 200).get("ride").isNull()).isTrue();
	}

	@Test
	void midwayAlightingIsCompletedButUncertainVehicleIsNotPublic() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], null), 201);
		body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);

		JsonNode completed = body(act(a, ride, "complete"), 200);

		assertThat(completed.get("status").asString()).isEqualTo("COMPLETED");
		assertThat(completed.at("/rating/canSubmit").asBoolean()).isTrue();
		assertThat(completed.at("/rating/publicEligible").asBoolean()).isFalse();
	}

	@Test
	void completeBeforeBoardingIsConflict() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);

		error(act(a, ride, "complete"), 409);
		assertThat(status(a, ride)).isEqualTo("SELECTED");
	}

	@Test
	void cancelWrongBusFromSelectedOrRiding() throws Exception {
		JsonNode selected = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		JsonNode cancelled = body(act(a, selected, "cancel"), 200);
		assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
		assertThat(cancelled.at("/rating/canSubmit").asBoolean()).as("취소 Ride는 평가 대상 아님").isFalse();
		assertThat(cancelled.at("/rating/publicEligible").isNull()).isTrue();
		assertThat(body(act(a, selected, "cancel"), 200).get("endedAt").asString())
			.isEqualTo(cancelled.get("endedAt").asString());

		JsonNode riding = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(board(a, riding, "{\"method\":\"USER_CONFIRM\"}"), 200);
		assertThat(body(act(a, riding, "cancel"), 200).get("boardedAt").isNull()).isFalse();
	}

	@Test
	void finishedRidesCannotChangeState() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);
		body(act(a, ride, "complete"), 200);

		error(act(a, ride, "cancel"), 409);
		error(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 409);
		error(destination(a, ride, out[2]), 409);

		JsonNode cancelled = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(act(a, cancelled, "cancel"), 200);
		error(act(a, cancelled, "complete"), 409);
		error(board(a, cancelled, "{\"method\":\"USER_CONFIRM\"}"), 409);
	}

	@Test
	void unboardedSelectionExpires() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		clock.advance(Duration.ofMinutes(9));
		assertThat(body(perform(get("/api/v1/rides/active"), a), 200).get("ride").isNull()).isFalse();

		clock.advance(Duration.ofMinutes(1));

		assertThat(body(perform(get("/api/v1/rides/active"), a), 200).get("ride").isNull()).isTrue();
		JsonNode expired = body(perform(get("/api/v1/rides/" + ride.get("rideId").asString()), a), 200);
		assertThat(expired.get("status").asString()).isEqualTo("EXPIRED");
		assertThat(expired.get("endedAt").asString()).isEqualTo("2026-10-13T09:10:00+09:00");
		error(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 409);
		error(act(a, ride, "cancel"), 409);
		// 만료 뒤에는 새로 고를 수 있다.
		body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
	}

	@Test
	void ridingIsNeverExpiredOrAutoCompleted() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);
		// 원천에서 차량이 사라져도(빈 도착) 상태를 바꾸지 않는다.
		source.behavior = stop -> new ArrivalSnapshot(null, now(), List.of());
		clock.advance(Duration.ofHours(3));

		assertThat(status(a, ride)).isEqualTo("RIDING");
	}

	// 목적지 변경 -----------------------------------------------------------------

	@Test
	void destinationChangesOnlyToLaterStopOnSameRouteDirection() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);

		JsonNode changed = body(destination(a, ride, out[1]), 200);
		assertThat(changed.at("/destination/routeStopId").asString()).isEqualTo(s(out[1]));
		assertThat(body(destination(a, ride, out[1]), 200).at("/destination/sequence").asInt()).isEqualTo(2);

		error(destination(a, ride, out[0]), 400);
		error(destination(a, ride, in1), 400);
		error(destination(a, ride, r2Dest), 400);
		error(destination(a, ride, 999999999L), 404);
		error(perform(patch("/api/v1/rides/" + ride.get("rideId").asString() + "/destination")
			.contentType(MediaType.APPLICATION_JSON).content("{}"), a), 400);
	}

	// 소유권 -----------------------------------------------------------------------

	@Test
	void otherInstallationCannotSeeOrChangeRide() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		String path = "/api/v1/rides/" + ride.get("rideId").asString();

		error(perform(get(path), b), 404);
		error(board(b, ride, "{\"method\":\"USER_CONFIRM\"}"), 404);
		error(act(b, ride, "complete"), 404);
		error(act(b, ride, "cancel"), 404);
		error(destination(b, ride, out[1]), 404);
		assertThat(body(perform(get("/api/v1/rides/active"), b), 200).get("ride").isNull()).isTrue();
		assertThat(status(a, ride)).isEqualTo("SELECTED");
		error(perform(get("/api/v1/rides/not-a-uuid"), a), 404);
	}

	// 동시 요청 ---------------------------------------------------------------------

	@Test
	void concurrentCompleteIsAppliedOnce() throws Exception {
		JsonNode ride = body(create(a, UUID.randomUUID(), out[0], out[3], vehicleV), 201);
		body(board(a, ride, "{\"method\":\"USER_CONFIRM\"}"), 200);

		List<MvcResult> results = parallel(8, () -> act(a, ride, "complete"));

		assertThat(results).allSatisfy(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
		assertThat(results.stream().map(r -> read(r).get("endedAt").asString()).distinct()).hasSize(1);
		assertThat(status(a, ride)).isEqualTo("COMPLETED");
	}

	@Test
	void concurrentCreateWithSameKeyMakesOneRide() throws Exception {
		UUID key = UUID.randomUUID();

		List<MvcResult> results = parallel(8, () -> create(a, key, out[0], out[3], vehicleV));

		assertThat(results.stream().filter(r -> r.getResponse().getStatus() == 201)).hasSize(1);
		assertThat(results.stream().filter(r -> r.getResponse().getStatus() == 200)).hasSize(7);
		assertThat(results.stream().map(r -> read(r).get("rideId").asString()).distinct()).hasSize(1);
		assertThat(rideCount(a)).isEqualTo(1);
	}

	@Test
	void concurrentCreateWithDifferentKeysKeepsOneActiveRide() throws Exception {
		List<MvcResult> results = parallel(8, () -> create(a, UUID.randomUUID(), out[0], out[3], null));

		assertThat(results.stream().filter(r -> r.getResponse().getStatus() == 201)).hasSize(1);
		assertThat(results.stream().filter(r -> r.getResponse().getStatus() == 409)).hasSize(7);
		assertThat(rideCount(a)).isEqualTo(1);
	}

	// helpers -----------------------------------------------------------------------

	private MvcResult create(String token, UUID key, long boarding, long destination, Long vehicle) throws Exception {
		return perform(post("/api/v1/rides").header("Idempotency-Key", key.toString())
			.contentType(MediaType.APPLICATION_JSON).content(createBody(boarding, destination, vehicle)), token);
	}

	private static String createBody(long boarding, long destination, Long vehicle) {
		return "{\"boardingRouteStopId\":\"" + boarding + "\",\"destinationRouteStopId\":\"" + destination
				+ "\",\"candidateVehicleId\":" + (vehicle == null ? "null" : "\"" + vehicle + "\"") + "}";
	}

	private MvcResult board(String token, JsonNode ride, String requestBody) throws Exception {
		return perform(post("/api/v1/rides/" + ride.get("rideId").asString() + "/board")
			.contentType(MediaType.APPLICATION_JSON).content(requestBody), token);
	}

	private MvcResult act(String token, JsonNode ride, String action) throws Exception {
		return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
			.post("/api/v1/rides/" + ride.get("rideId").asString() + "/" + action), token);
	}

	private MvcResult destination(String token, JsonNode ride, long destination) throws Exception {
		return perform(patch("/api/v1/rides/" + ride.get("rideId").asString() + "/destination")
			.contentType(MediaType.APPLICATION_JSON).content("{\"destinationRouteStopId\":\"" + destination + "\"}"),
				token);
	}

	private void cancel(String token, JsonNode ride) throws Exception {
		body(act(token, ride, "cancel"), 200);
	}

	private String status(String token, JsonNode ride) throws Exception {
		return body(perform(get("/api/v1/rides/" + ride.get("rideId").asString()), token), 200).get("status")
			.asString();
	}

	private MvcResult perform(MockHttpServletRequestBuilder request, String token) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
	}

	private JsonNode body(MvcResult result, int status) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		JsonNode node = json.readTree(raw);
		if (node.has("rideId")) {
			assertThat(contract.validateComponent("Ride", raw)).as("Ride 계약").isEmpty();
		}
		return node;
	}

	private JsonNode read(MvcResult result) {
		try {
			return json.readTree(result.getResponse().getContentAsString());
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private void error(MvcResult result, int status) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(status);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
	}

	private List<MvcResult> parallel(int count, Callable<MvcResult> call) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(count);
		try {
			List<Future<MvcResult>> futures = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				futures.add(pool.submit(call));
			}
			List<MvcResult> results = new ArrayList<>();
			for (Future<MvcResult> future : futures) {
				results.add(future.get());
			}
			return results;
		}
		finally {
			pool.shutdown();
		}
	}

	private int rideCount(String token) throws Exception {
		UUID installation = UUID.fromString(perform(get("/api/v1/rides/active"), token).getRequest()
			.getAttribute("installationId").toString());
		return jdbc.sql("SELECT count(*) FROM jinjubus.ride WHERE installation_id = :i").param("i", installation)
			.query(Integer.class).single();
	}

	private long routeStopOf(String routePrefix, int sequence) {
		return jdbc.sql("""
				SELECT rs.id FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id = rs.route_id
				WHERE r.source_route_id = :route AND rs.stop_sequence = :seq
				""").param("route", routePrefix + "-" + u).param("seq", sequence).query(Long.class).single();
	}

	private String register() throws Exception {
		MvcResult result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
			.post("/api/v1/installations")).andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("token").asString();
	}

	private long stop(String name, double lat, double lng) {
		return jdbc.sql("""
				INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude)
				VALUES ('LIVE', :id, :name, :lat, :lng) RETURNING id
				""").param("id", name + "-" + u).param("name", name).param("lat", lat).param("lng", lng)
			.query(Long.class).single();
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

	private OffsetDateTime now() {
		return OffsetDateTime.now(clock);
	}

	private static String s(long id) {
		return Long.toString(id);
	}

	static class StubSource implements ArrivalSource {

		volatile Function<String, ArrivalSnapshot> behavior;

		@Override
		public ArrivalSnapshot fetch(SourceMode mode, String sourceStopId) {
			return behavior.apply(sourceStopId);
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Stubs {

		@Bean
		@Primary
		StubSource stubRideArrivalSource() {
			return new StubSource();
		}

		@Bean
		@Primary
		MutableClock rideTestClock() {
			return new MutableClock(START, SEOUL);
		}
	}
}
