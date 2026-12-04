package io.github.minsdevs.jinjubus.ride;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.alert.PushSender;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.SourceMode;
import io.github.minsdevs.jinjubus.transit.VehiclePositionSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-57 Ride 진행 정보 → 하차 알림 연결. 차량 위치 원천은 고정 샘플(stub), 푸시 제공자는 기록용 가짜다.
 * 정상 진행·반대 방향·다른 노선·재방문·위치 소실·오래된 정보·목적지 통과·원천 실패·재실행/중복 확인을 재생한다.
 * DEMO 데이터 종류이며 LIVE 진행 정보는 원천 한계(G1 FAIL_FOR_LIVE)로 만들지 않는다(LiveSourceApiTests).
 *
 * 시험 노선 P(방향 0): 1:S1 → 2:S2 → 3:S3 → 4:S4 → 5:S5(목적지) → 6:S6 → 7:S2(재방문). 방향 1: 1:S9.
 */
@SpringBootTest(properties = { "jinjubus.data.source-mode=DEMO", "jinjubus.data.stale-after=PT2M" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, RideProgressTests.Fakes.class })
class RideProgressTests {

	private static final String ROUTE = "DEMO-P";

	private static OpenApiDocument contract;

	@Autowired
	private RideProgressService progress;

	@Autowired
	private StubPositions positions;

	@Autowired
	private RecordingSender sender;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private MockMvc mvc;

	private final JsonMapper json = JsonMapper.builder().build();

	private long route;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void seed() {
		positions.clear();
		sender.reset();
		// poll은 DB 전체의 RIDING Ride를 보므로 이전 테스트의 Ride를 끝낸다.
		jdbc.sql("UPDATE jinjubus.ride SET status = 'COMPLETED', ended_at = now() WHERE status = 'RIDING'").update();
		route = id("""
				INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('DEMO', 'DEMO-P', 'P')
				ON CONFLICT (source_mode, source_route_id) DO UPDATE SET route_no = EXCLUDED.route_no RETURNING id""");
		String[] stops = { "S1", "S2", "S3", "S4", "S5", "S6", "S2" };
		for (int i = 0; i < stops.length; i++) {
			occurrence("0", i + 1, stop(stops[i]));
		}
		occurrence("1", 1, stop("S9"));
	}

	// 정상 진행 -------------------------------------------------------------------------

	@Test
	void progressSendsTwoThenOneOnceAndShowsInRide() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);

		positions.at(bus, "S1", null, 5);
		assertThat(progress.poll()).isZero();
		JsonNode view = rideView(user, ride);
		assertThat(view.at("/progress/currentSequence").asInt()).isEqualTo(1);
		assertThat(view.at("/progress/remainingStops").asInt()).isEqualTo(4);
		assertThat(view.at("/progress/meta/sourceMode").asString()).isEqualTo("DEMO");
		assertThat(view.at("/progress/meta/freshnessState").asString()).isEqualTo("FRESH");
		assertThat(view.at("/progress/meta/notices")).isEmpty();

		positions.at(bus, "S3", null, 5);
		assertThat(progress.poll()).isEqualTo(1);
		assertThat(progress.poll()).as("같은 관측 반복").isZero();
		positions.at(bus, "S4", null, 5);
		assertThat(progress.poll()).isEqualTo(1);
		positions.at(bus, "S5", null, 5);
		assertThat(progress.poll()).as("도착(남은 0)은 이미 보낸 기준 1").isZero();

		assertThat(sender.thresholds(ride)).containsExactly(2, 1);
		assertThat(rideView(user, ride).get("status").asString()).as("목적지 도착으로 자동 완료하지 않음")
			.isEqualTo("RIDING");
	}

	@Test
	void revisitedStopNeedsSourceSequence() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);

		positions.at(bus, "S2", null, 5);
		// S2는 순서 2와 7 두 번 나온다. 순서를 모르면 첫 occurrence를 고르지 않는다.
		jdbc.sql("UPDATE jinjubus.ride SET destination_route_stop_id = :d WHERE id = :r")
			.param("d", occurrenceId("0", 6)).param("r", ride).update();
		JsonNode ambiguous = rideView(user, ride);
		assertThat(ambiguous.at("/progress/currentSequence").isNull()).isTrue();
		assertThat(ambiguous.at("/progress/remainingStops").isNull()).isTrue();
		assertThat(texts(ambiguous.at("/progress/meta/notices"))).containsExactly("VEHICLE_UNCERTAIN");

		positions.at(bus, "S2", 2, 5);
		assertThat(rideView(user, ride).at("/progress/remainingStops").asInt()).isEqualTo(4);
		positions.at(bus, "S2", 9, 5);
		assertThat(rideView(user, ride).at("/progress/currentSequence").isNull()).as("원천 순서가 맞지 않으면 보류")
			.isTrue();
	}

	// 실패 재생 -------------------------------------------------------------------------

	@Test
	void oppositeDirectionOrOtherRouteHoldsProgress() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);

		positions.set(bus, new VehiclePositionSource.VehiclePosition(ROUTE, "1", "S4", null), 5);
		JsonNode opposite = rideView(user, ride);
		assertThat(opposite.at("/progress/remainingStops").isNull()).as("반대 방향이면 같은 정류장이어도 보류").isTrue();
		assertThat(texts(opposite.at("/progress/meta/notices"))).containsExactly("VEHICLE_UNCERTAIN");
		assertThat(progress.poll()).isZero();

		positions.set(bus, new VehiclePositionSource.VehiclePosition("DEMO-OTHER", "0", "S4", null), 5);
		assertThat(rideView(user, ride).at("/progress/remainingStops").isNull()).isTrue();
		positions.set(bus, new VehiclePositionSource.VehiclePosition(ROUTE, null, "S4", null), 5);
		assertThat(rideView(user, ride).at("/progress/remainingStops").isNull()).as("방향 모름").isTrue();
		assertThat(progress.poll()).isZero();
		assertThat(sender.thresholds(ride)).isEmpty();
	}

	@Test
	void vanishedVehicleIsNotReplacedByAnother() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		String other = vehicleNo();
		UUID ride = riding(user.id(), bus);
		long vehicle = rideVehicle(ride);

		positions.at(other, "S4", null, 5);
		positions.missing(bus);
		JsonNode view = rideView(user, ride);
		assertThat(view.at("/progress/currentSequence").isNull()).isTrue();
		assertThat(texts(view.at("/progress/meta/notices"))).containsExactly("VEHICLE_UNCERTAIN");
		assertThat(view.at("/vehicle/vehicleNo").asString()).isEqualTo(bus);
		assertThat(progress.poll()).isZero();
		assertThat(rideVehicle(ride)).as("가까운 다른 차량으로 바꾸지 않음").isEqualTo(vehicle);
		assertThat(view.get("status").asString()).isEqualTo("RIDING");
	}

	@Test
	void staleOrUnknownObservationNeverAlerts() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);

		positions.at(bus, "S3", null, 600);
		JsonNode stale = rideView(user, ride);
		assertThat(stale.at("/progress/meta/freshnessState").asString()).isEqualTo("STALE");
		assertThat(texts(stale.at("/progress/meta/notices"))).containsExactly("STALE_DATA");
		assertThat(stale.at("/progress/remainingStops").asInt()).isEqualTo(2);
		assertThat(progress.poll()).isZero();

		positions.at(bus, "S4", null, null);
		JsonNode unknown = rideView(user, ride);
		assertThat(unknown.at("/progress/meta/freshnessState").asString()).isEqualTo("UNKNOWN");
		assertThat(unknown.at("/progress/meta/observedAt").isNull()).isTrue();
		assertThat(progress.poll()).isZero();
		assertThat(sender.thresholds(ride)).isEmpty();

		positions.at(bus, "S4", null, 5);
		assertThat(progress.poll()).as("최신 정보가 오면 그때 판단").isEqualTo(1);
		assertThat(sender.thresholds(ride)).containsExactly(1);
	}

	@Test
	void passedDestinationGivesNoNumberAndKeepsRide() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);

		positions.at(bus, "S6", null, 5);
		JsonNode view = rideView(user, ride);
		assertThat(view.at("/progress/currentSequence").asInt()).isEqualTo(6);
		assertThat(view.at("/progress/remainingStops").isNull()).as("음수·0으로 보정하지 않음").isTrue();
		assertThat(progress.poll()).isZero();
		assertThat(view.get("status").asString()).isEqualTo("RIDING");
	}

	@Test
	void sourceFailureKeepsRideAndOtherRidesStillProgress() throws Exception {
		Installation broken = register();
		Installation fine = register();
		String brokenBus = vehicleNo();
		String fineBus = vehicleNo();
		UUID brokenRide = riding(broken.id(), brokenBus);
		UUID fineRide = riding(fine.id(), fineBus);

		positions.fail(brokenBus);
		positions.at(fineBus, "S3", null, 5);
		JsonNode view = rideView(broken, brokenRide);
		assertThat(view.get("progress").isNull()).as("원천 실패면 진행 정보 없음, Ride 유지").isTrue();
		assertThat(view.get("status").asString()).isEqualTo("RIDING");

		assertThat(progress.poll()).isEqualTo(1);
		assertThat(sender.thresholds(fineRide)).containsExactly(2);
		assertThat(sender.thresholds(brokenRide)).isEmpty();
	}

	@Test
	void repeatedAndConcurrentPollsSendEachAlertOnce() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);
		positions.at(bus, "S3", null, 5);

		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				results.add(pool.submit(progress::poll));
			}
			int sent = 0;
			for (Future<Integer> result : results) {
				sent += result.get(10, TimeUnit.SECONDS);
			}
			assertThat(sent).isEqualTo(1);
		}
		finally {
			pool.shutdownNow();
		}
		// 서버 재시작 뒤 같은 관측을 다시 받아도(새 poll) 과거 알림을 다시 보내지 않는다.
		assertThat(progress.poll()).isZero();
		assertThat(sender.thresholds(ride)).containsExactly(2);
		assertThat(jdbc.sql("SELECT count(*) FROM jinjubus.notification_delivery WHERE ride_id = :r").param("r", ride)
			.query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void endedRidesAreNotTracked() throws Exception {
		Installation user = register();
		String bus = vehicleNo();
		UUID ride = riding(user.id(), bus);
		positions.at(bus, "S4", null, 5);

		MvcResult cancelled = mvc.perform(post("/api/v1/rides/" + ride + "/cancel")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token())).andReturn();
		assertThat(cancelled.getResponse().getStatus()).isEqualTo(200);
		assertThat(json.readTree(cancelled.getResponse().getContentAsString()).get("progress").isNull()).isTrue();
		assertThat(progress.poll()).isZero();
		assertThat(sender.thresholds(ride)).isEmpty();
	}

	// 도움 함수 -------------------------------------------------------------------------

	private JsonNode rideView(Installation user, UUID ride) throws Exception {
		MvcResult result = mvc.perform(get("/api/v1/rides/" + ride).header(HttpHeaders.AUTHORIZATION,
				"Bearer " + user.token())).andReturn();
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(200);
		assertThat(contract.validateComponent("Ride", raw)).as(raw).isEmpty();
		return json.readTree(raw);
	}

	private Installation register() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andReturn();
		JsonNode body = json.readTree(result.getResponse().getContentAsString());
		UUID id = UUID.fromString(body.get("installationId").asString());
		String token = body.get("token").asString();
		jdbc.sql("INSERT INTO jinjubus.push_device (installation_id, platform, expo_push_token) VALUES (:i, 'IOS', :t)")
			.param("i", id).param("t", "ExponentPushToken[progress-" + id + "]").update();
		return new Installation(id, token);
	}

	/** 탑승 확인까지 끝난 DEMO Ride. 출발 S1(순서 1), 목적지 S5(순서 5), 차량 확정. */
	private UUID riding(UUID installation, String vehicleNo) {
		long vehicle = id("INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('DEMO', '" + vehicleNo
				+ "') RETURNING id");
		return jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, vehicle_id, status,
					verification_method, verification_result, boarded_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), 'DEMO', :route, '0', :b, :d, :v, 'RIDING',
					'USER_CONFIRM', 'CONFIRMED', now())
				RETURNING id
				""").param("inst", installation).param("route", route).param("b", occurrenceId("0", 1))
			.param("d", occurrenceId("0", 5)).param("v", vehicle).query(UUID.class).single();
	}

	private long rideVehicle(UUID ride) {
		return jdbc.sql("SELECT vehicle_id FROM jinjubus.ride WHERE id = :r").param("r", ride).query(Long.class).single();
	}

	private long stop(String name) {
		return id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('DEMO', '" + name + "', '"
				+ name + "') ON CONFLICT (source_mode, source_stop_id) DO UPDATE SET name = EXCLUDED.name RETURNING id");
	}

	private void occurrence(String direction, int sequence, long stop) {
		jdbc.sql("""
				INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id)
				VALUES (:r, :d, :s, :stop) ON CONFLICT DO NOTHING""").param("r", route).param("d", direction)
			.param("s", sequence).param("stop", stop).update();
	}

	private long occurrenceId(String direction, int sequence) {
		return jdbc.sql("SELECT id FROM jinjubus.route_stop WHERE route_id = :r AND direction = :d AND stop_sequence = :s")
			.param("r", route).param("d", direction).param("s", sequence).query(Long.class).single();
	}

	private long id(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private static String vehicleNo() {
		return "DEMO-BUS-" + UUID.randomUUID().toString().substring(0, 8);
	}

	private static List<String> texts(JsonNode array) {
		List<String> values = new ArrayList<>();
		array.forEach(n -> values.add(n.asString()));
		return values;
	}

	record Installation(UUID id, String token) {
	}

	/** 차량번호별 고정 위치. 설정하지 않은 차량은 원천에 없음(position null). */
	static class StubPositions implements VehiclePositionSource {

		private final Map<String, Object> byVehicle = new ConcurrentHashMap<>();

		private static final Object FAIL = new Object();

		void clear() {
			byVehicle.clear();
		}

		void at(String vehicleNo, String stop, Integer sequence, Integer observedSecondsAgo) {
			set(vehicleNo, new VehiclePosition(ROUTE, "0", stop, sequence), observedSecondsAgo);
		}

		void set(String vehicleNo, VehiclePosition position, Integer observedSecondsAgo) {
			byVehicle.put(vehicleNo, new Entry(position, observedSecondsAgo));
		}

		void missing(String vehicleNo) {
			byVehicle.remove(vehicleNo);
		}

		void fail(String vehicleNo) {
			byVehicle.put(vehicleNo, FAIL);
		}

		@Override
		public PositionSnapshot locate(SourceMode mode, String sourceRouteId, String direction, String vehicleNo) {
			OffsetDateTime now = OffsetDateTime.now();
			Object entry = byVehicle.get(vehicleNo);
			if (entry == FAIL) {
				throw new ArrivalSourceException(ArrivalSourceException.Kind.TIMEOUT, "stub timeout");
			}
			if (!(entry instanceof Entry e)) {
				return new PositionSnapshot(null, now, null);
			}
			return new PositionSnapshot(e.observedSecondsAgo() == null ? null : now.minusSeconds(e.observedSecondsAgo()),
					now, e.position());
		}

		record Entry(VehiclePosition position, Integer observedSecondsAgo) {
		}
	}

	static class RecordingSender implements PushSender {

		private final List<Map<String, Object>> sent = Collections.synchronizedList(new ArrayList<>());

		void reset() {
			sent.clear();
		}

		List<Integer> thresholds(UUID ride) {
			synchronized (sent) {
				return sent.stream()
					.filter(d -> ride.toString().equals(d.get("rideId")))
					.map(d -> (Integer) d.get("threshold"))
					.toList();
			}
		}

		@Override
		public SendResult send(String expoPushToken, PushMessage message) {
			sent.add(message.data());
			return new SendResult(true, "ticket-" + sent.size(), null, false, false);
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		@Bean
		@Primary
		StubPositions stubPositions() {
			return new StubPositions();
		}

		@Bean
		@Primary
		RecordingSender recordingSender() {
			return new RecordingSender();
		}
	}
}
