package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.github.minsdevs.jinjubus.support.MutableClock;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException.Kind;

/** MIN-57 LIVE 도착 호출 묶기: 동시 요청 1회 호출·실패 미저장·TTL은 설정한 경우에만. */
class LiveArrivalCacheTest {

	private final MutableClock clock = new MutableClock(Instant.parse("2026-10-20T13:00:00Z"), ZoneId.of("Asia/Seoul"));

	private final AtomicInteger calls = new AtomicInteger();

	@Test
	void concurrentRequestsForSameStopShareOneSourceCall() throws Exception {
		LiveArrivalCache cache = new LiveArrivalCache(clock, null);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch entered = new CountDownLatch(1);
		Function<String, ArrivalSnapshot> slow = stop -> {
			calls.incrementAndGet();
			entered.countDown();
			await(release);
			return snapshot();
		};
		ExecutorService pool = Executors.newFixedThreadPool(8);
		try {
			List<Future<ArrivalSnapshot>> results = new ArrayList<>();
			results.add(pool.submit(() -> cache.get("JINJU:stop:1", slow)));
			assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
			for (int i = 0; i < 7; i++) {
				results.add(pool.submit(() -> cache.get("JINJU:stop:1", slow)));
			}
			Thread.sleep(200);
			release.countDown();
			ArrivalSnapshot first = results.get(0).get(5, TimeUnit.SECONDS);
			for (Future<ArrivalSnapshot> result : results) {
				assertThat(result.get(5, TimeUnit.SECONDS)).isSameAs(first);
			}
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(calls).hasValue(1);
	}

	@Test
	void withoutTtlSequentialRequestsCallAgain() {
		LiveArrivalCache cache = new LiveArrivalCache(clock, null);

		cache.get("JINJU:stop:1", this::load);
		cache.get("JINJU:stop:1", this::load);

		assertThat(calls).hasValue(2);
	}

	@Test
	void ttlReusesSuccessUntilExpiryPerStop() {
		LiveArrivalCache cache = new LiveArrivalCache(clock, Duration.ofSeconds(10));

		ArrivalSnapshot first = cache.get("JINJU:stop:1", this::load);
		clock.advance(Duration.ofSeconds(9));
		assertThat(cache.get("JINJU:stop:1", this::load)).as("받은 시각 그대로 재사용").isSameAs(first);
		cache.get("JINJU:stop:2", this::load);
		assertThat(calls).hasValue(2);

		clock.advance(Duration.ofSeconds(1));
		assertThat(cache.get("JINJU:stop:1", this::load)).isNotSameAs(first);
		assertThat(calls).hasValue(3);
	}

	@Test
	void failuresAreNotStoredSoTheNextRequestRecovers() {
		LiveArrivalCache cache = new LiveArrivalCache(clock, Duration.ofSeconds(10));
		Function<String, ArrivalSnapshot> failing = stop -> {
			calls.incrementAndGet();
			throw new ArrivalSourceException(Kind.TIMEOUT, "timeout");
		};

		assertThatThrownBy(() -> cache.get("JINJU:stop:1", failing)).isInstanceOf(ArrivalSourceException.class);
		assertThat(cache.get("JINJU:stop:1", this::load).arrivals()).isEmpty();
		assertThat(calls).hasValue(2);
	}

	private ArrivalSnapshot load(String stop) {
		calls.incrementAndGet();
		return snapshot();
	}

	private ArrivalSnapshot snapshot() {
		return new ArrivalSnapshot(null, OffsetDateTime.now(clock), List.of());
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(5, TimeUnit.SECONDS);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}
}
