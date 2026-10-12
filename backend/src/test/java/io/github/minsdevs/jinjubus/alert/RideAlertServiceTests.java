package io.github.minsdevs.jinjubus.alert;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.alert.RideAlertService.Outcome;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import io.github.minsdevs.jinjubus.transit.TransitViews.FreshnessState;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-47 서버 하차 알림. 진행 정보는 고정 샘플(남은 정류장 수·최신성)로 넣고, 푸시 제공자는 기록용 가짜로 바꾼다.
 * 실제 Expo 발송·기기 수신은 MIN-59에서 확인한다. 동시 요청을 시험하려고 롤백 대신 테스트마다 새 Ride를 만든다.
 */
@SpringBootTest(properties = "jinjubus.push.max-attempts=3")
@Import({ TestcontainersConfiguration.class, RideAlertServiceTests.Fakes.class })
@ExtendWith(OutputCaptureExtension.class)
class RideAlertServiceTests {

	private static final FreshnessState FRESH = FreshnessState.FRESH;

	private static OpenApiDocument contract;

	@Autowired
	private RideAlertService alerts;

	@Autowired
	private FakeSender sender;

	@Autowired
	private JdbcClient jdbc;

	private UUID installation;

	private UUID ride;

	private String pushToken;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void seed() {
		sender.reset();
		// 재시도는 DB 전체의 실패 기록을 보므로, 이전 테스트의 진행 중 Ride를 끝내 서로 섞이지 않게 한다.
		jdbc.sql("UPDATE jinjubus.ride SET status = 'COMPLETED', ended_at = now() WHERE status = 'RIDING'").update();
		String u = UUID.randomUUID().toString().substring(0, 8);
		installation = jdbc.sql("INSERT INTO jinjubus.installation (token_hash) VALUES (sha256(gen_random_uuid()::text::bytea)) RETURNING id")
			.query(UUID.class).single();
		long stopA = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'A-" + u + "', 'A') RETURNING id");
		long stopB = id("INSERT INTO jinjubus.stop (source_mode, source_stop_id, name) VALUES ('LIVE', 'B-" + u + "', 'B') RETURNING id");
		long route = id("INSERT INTO jinjubus.route (source_mode, source_route_id, route_no) VALUES ('LIVE', 'R-" + u + "', '1') RETURNING id");
		long boarding = id("INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id) VALUES (" + route + ", '0', 1, " + stopA + ") RETURNING id");
		long destination = id("INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id) VALUES (" + route + ", '0', 9, " + stopB + ") RETURNING id");
		ride = jdbc.sql("""
				INSERT INTO jinjubus.ride (installation_id, create_idempotency_key, create_request_hash, source_mode,
					route_id, direction, boarding_route_stop_id, destination_route_stop_id, status, boarded_at)
				VALUES (:inst, gen_random_uuid(), sha256('x'), 'LIVE', :route, '0', :b, :d, 'RIDING', now())
				RETURNING id
				""").param("inst", installation).param("route", route).param("b", boarding).param("d", destination)
			.query(UUID.class).single();
		pushToken = "ExponentPushToken[alert-test-" + u + "]";
		jdbc.sql("INSERT INTO jinjubus.push_device (installation_id, platform, expo_push_token) VALUES (:i, 'IOS', :t)")
			.param("i", installation).param("t", pushToken).update();
	}

	@Test
	void farFromDestinationSendsNothing() {
		for (int remaining : new int[] { 8, 5, 3 }) {
			assertThat(alerts.onProgress(ride, remaining, FRESH)).isEqualTo(Outcome.NOT_DUE);
		}
		assertThat(sender.sent()).isEmpty();
		assertThat(rows()).isEmpty();
	}

	@Test
	void twoThenOneSendsEachThresholdOnce() throws Exception {
		assertThat(alerts.onProgress(ride, 3, FRESH)).isEqualTo(Outcome.NOT_DUE);
		assertThat(alerts.onProgress(ride, 2, FRESH)).isEqualTo(Outcome.SENT);
		assertThat(alerts.onProgress(ride, 2, FRESH)).isEqualTo(Outcome.ALREADY_HANDLED);
		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.SENT);
		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.ALREADY_HANDLED);
		assertThat(alerts.onProgress(ride, 0, FRESH)).isEqualTo(Outcome.ALREADY_HANDLED);

		assertThat(sender.sent()).extracting(s -> s.message().data().get("threshold")).containsExactly(2, 1);
		assertThat(sender.sent()).allSatisfy(s -> assertThat(s.token()).isEqualTo(pushToken));
		assertThat(rows()).containsExactly(Map.of("threshold", 1, "status", "SENT"), Map.of("threshold", 2, "status", "SENT"));
		// 알림 data는 계약의 PushRideAlert와 같다.
		String data = JsonMapper.builder().build().writeValueAsString(sender.sent().get(0).message().data());
		assertThat(contract.validateComponent("PushRideAlert", data)).isEmpty();
		assertThat(data).contains("\"rideId\":\"" + ride + "\"").contains("\"remainingStops\":2");
	}

	@Test
	void jumpFromThreeToOneSendsOnlyTheUrgentAlert() {
		assertThat(alerts.onProgress(ride, 3, FRESH)).isEqualTo(Outcome.NOT_DUE);
		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.SENT);
		// 데이터가 다시 2로 보여도 이미 지난 기준은 보내지 않는다.
		assertThat(alerts.onProgress(ride, 2, FRESH)).isEqualTo(Outcome.ALREADY_HANDLED);

		assertThat(sender.sent()).hasSize(1);
		assertThat(rows()).containsExactly(Map.of("threshold", 1, "status", "SENT"), Map.of("threshold", 2, "status", "SKIPPED"));
	}

	@Test
	void staleUnknownOrMissingProgressSendsNothing() {
		assertThat(alerts.onProgress(ride, 1, FreshnessState.STALE)).isEqualTo(Outcome.NOT_DUE);
		assertThat(alerts.onProgress(ride, 1, FreshnessState.UNKNOWN)).isEqualTo(Outcome.NOT_DUE);
		assertThat(alerts.onProgress(ride, null, FRESH)).isEqualTo(Outcome.NOT_DUE);
		assertThat(alerts.onProgress(ride, -1, FRESH)).isEqualTo(Outcome.NOT_DUE);
		assertThat(alerts.onProgress(UUID.randomUUID(), 1, FRESH)).isEqualTo(Outcome.NOT_DUE);
		assertThat(sender.sent()).isEmpty();
	}

	@Test
	void endedOrNotBoardedRideGetsNoNewAlert() {
		assertThat(alerts.onProgress(ride, 2, FRESH)).isEqualTo(Outcome.SENT);
		setStatus("COMPLETED");

		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.NOT_DUE);
		setStatus("CANCELLED");
		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.NOT_DUE);
		assertThat(sender.sent()).hasSize(1);
	}

	@Test
	void missingOrInvalidatedPushTokenIsRecordedNotRetried() {
		jdbc.sql("UPDATE jinjubus.push_device SET invalidated_at = now() WHERE installation_id = :i")
			.param("i", installation).update();

		assertThat(alerts.onProgress(ride, 2, FRESH)).isEqualTo(Outcome.FAILED);
		assertThat(alerts.retryFailed()).isZero();

		assertThat(sender.sent()).isEmpty();
		assertThat(delivery(2)).containsEntry("status", "FAILED").containsEntry("error_code", "NO_PUSH_TOKEN")
			.containsEntry("attempt_count", 0);
	}

	@Test
	void transientFailureIsRetriedUntilSent() {
		sender.next(() -> PushSender.SendResult.failed("HTTP_503", true));
		assertThat(alerts.onProgress(ride, 2, FRESH)).isEqualTo(Outcome.FAILED);
		assertThat(delivery(2)).containsEntry("status", "FAILED").containsEntry("attempt_count", 1);

		assertThat(alerts.retryFailed()).isEqualTo(1);

		assertThat(delivery(2)).containsEntry("status", "SENT").containsEntry("attempt_count", 2)
			.containsEntry("expo_ticket_id", "ticket-2");
		assertThat(sender.sent()).hasSize(2);
	}

	@Test
	void retryStopsAtMaxAttempts() {
		sender.always(() -> PushSender.SendResult.failed("NETWORK", true));
		alerts.onProgress(ride, 2, FRESH);

		assertThat(alerts.retryFailed()).isZero();
		assertThat(alerts.retryFailed()).isZero();
		alerts.retryFailed();

		assertThat(delivery(2)).containsEntry("status", "FAILED").containsEntry("attempt_count", 3);
		assertThat(sender.sent()).hasSize(3);
	}

	@Test
	void permanentFailureIsNotRetried() {
		sender.next(() -> PushSender.SendResult.failed("InvalidCredentials", false));
		alerts.onProgress(ride, 2, FRESH);

		assertThat(alerts.retryFailed()).isZero();
		assertThat(sender.sent()).hasSize(1);
	}

	@Test
	void retryStopsWhenRideEnds() {
		sender.next(() -> PushSender.SendResult.failed("HTTP_429", true));
		alerts.onProgress(ride, 1, FRESH);
		setStatus("COMPLETED");

		assertThat(alerts.retryFailed()).isZero();
		assertThat(sender.sent()).hasSize(1);
		assertThat(delivery(1)).containsEntry("status", "FAILED");
	}

	@Test
	void olderThresholdRetryIsSkippedOnceUrgentAlertExists() {
		sender.next(() -> PushSender.SendResult.failed("HTTP_503", true));
		alerts.onProgress(ride, 2, FRESH);
		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.SENT);

		alerts.retryFailed();

		assertThat(delivery(2)).containsEntry("status", "SKIPPED");
		assertThat(sender.sent()).hasSize(2);
	}

	@Test
	void deviceNotRegisteredInvalidatesToken() {
		sender.next(PushSender.SendResult::deviceNotRegistered);
		alerts.onProgress(ride, 2, FRESH);

		assertThat(alerts.retryFailed()).isZero();
		assertThat(jdbc.sql("SELECT invalidated_at IS NOT NULL FROM jinjubus.push_device WHERE installation_id = :i")
			.param("i", installation).query(Boolean.class).single()).isTrue();
		// 무효 토큰에는 다음 기준도 보내지 않는다.
		assertThat(alerts.onProgress(ride, 1, FRESH)).isEqualTo(Outcome.FAILED);
		assertThat(sender.sent()).hasSize(1);
	}

	@Test
	void concurrentSameProgressSendsOnce() throws Exception {
		List<Outcome> outcomes = parallel(8, () -> alerts.onProgress(ride, 2, FRESH));

		assertThat(outcomes).filteredOn(o -> o == Outcome.SENT).hasSize(1);
		assertThat(outcomes).filteredOn(o -> o == Outcome.ALREADY_HANDLED).hasSize(7);
		assertThat(sender.sent()).hasSize(1);
	}

	@Test
	void pushTokenIsNeverLogged(CapturedOutput output) {
		alerts.onProgress(ride, 2, FRESH);
		sender.next(() -> PushSender.SendResult.failed("HTTP_503", true));
		alerts.onProgress(ride, 1, FRESH);

		assertThat(output.getAll()).contains("Ride alert accepted").contains("Ride alert failed").doesNotContain(pushToken);
	}

	private void setStatus(String status) {
		jdbc.sql("UPDATE jinjubus.ride SET status = :s, ended_at = now() WHERE id = :id").param("s", status)
			.param("id", ride).update();
	}

	private List<Map<String, Object>> rows() {
		return jdbc.sql("SELECT threshold::int AS threshold, status FROM jinjubus.notification_delivery WHERE ride_id = :r ORDER BY threshold")
			.param("r", ride).query().listOfRows();
	}

	private Map<String, Object> delivery(int threshold) {
		return jdbc.sql("""
				SELECT status, error_code, attempt_count::int AS attempt_count, expo_ticket_id
				FROM jinjubus.notification_delivery WHERE ride_id = :r AND threshold = :t
				""").param("r", ride).param("t", threshold).query().singleRow();
	}

	private long id(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private static <T> List<T> parallel(int count, Callable<T> call) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(count);
		try {
			List<Future<T>> futures = new ArrayList<>();
			for (int i = 0; i < count; i++) {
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

	/** 보낸 내용을 기록하는 가짜 제공자. 기본은 접수 성공(ticket-번호). */
	static class FakeSender implements PushSender {

		private final List<Sent> sent = Collections.synchronizedList(new ArrayList<>());

		private final List<Supplier<SendResult>> queued = Collections.synchronizedList(new ArrayList<>());

		private volatile Supplier<SendResult> always;

		void reset() {
			sent.clear();
			queued.clear();
			always = null;
		}

		void next(Supplier<SendResult> result) {
			queued.add(result);
		}

		void always(Supplier<SendResult> result) {
			always = result;
		}

		List<Sent> sent() {
			return List.copyOf(sent);
		}

		@Override
		public SendResult send(String expoPushToken, PushMessage message) {
			sent.add(new Sent(expoPushToken, message));
			if (always != null) {
				return always.get();
			}
			synchronized (queued) {
				if (!queued.isEmpty()) {
					return queued.remove(0).get();
				}
			}
			return SendResult.ok("ticket-" + sent.size());
		}

		record Sent(String token, PushMessage message) {
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		@Bean
		@Primary
		FakeSender fakePushSender() {
			return new FakeSender();
		}
	}
}
