package io.github.minsdevs.jinjubus.transit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;

/**
 * LIVE 도착 원천 호출을 정류장별로 묶는다(MIN-57). 공공 API 호출 수를 사용자 수만큼 늘리지 않기 위함이다.
 * <ul>
 * <li>같은 정류장을 동시에 묻는 요청은 원천을 한 번만 부르고 그 결과(또는 실패)를 나눠 쓴다.</li>
 * <li>ttl이 있으면 성공한 결과를 그 시간 동안 재사용한다. fetchedAt은 실제로 받은 시각 그대로다.
 * 운영 TTL은 미정(MIN-43)이라 기본은 비어 있고, 비어 있으면 동시 요청만 묶는다.</li>
 * <li>실패는 저장하지 않는다. 다음 요청은 원천을 다시 부른다(복구 후 재조회).</li>
 * </ul>
 */
class LiveArrivalCache {

	private final Clock clock;

	private final Duration ttl;

	private final ConcurrentHashMap<String, CompletableFuture<ArrivalSnapshot>> inFlight = new ConcurrentHashMap<>();

	private final ConcurrentHashMap<String, Cached> cached = new ConcurrentHashMap<>();

	LiveArrivalCache(Clock clock, Duration ttl) {
		this.clock = clock;
		this.ttl = ttl == null || ttl.isZero() || ttl.isNegative() ? null : ttl;
	}

	ArrivalSnapshot get(String sourceStopId, Function<String, ArrivalSnapshot> loader) {
		if (ttl != null) {
			Cached hit = cached.get(sourceStopId);
			if (hit != null && clock.instant().isBefore(hit.expiresAt())) {
				return hit.snapshot();
			}
		}
		CompletableFuture<ArrivalSnapshot> mine = new CompletableFuture<>();
		CompletableFuture<ArrivalSnapshot> running = inFlight.putIfAbsent(sourceStopId, mine);
		if (running != null) {
			return join(running);
		}
		try {
			ArrivalSnapshot snapshot = loader.apply(sourceStopId);
			if (ttl != null) {
				cached.put(sourceStopId, new Cached(snapshot, clock.instant().plus(ttl)));
			}
			mine.complete(snapshot);
			return snapshot;
		}
		catch (RuntimeException ex) {
			mine.completeExceptionally(ex);
			throw ex;
		}
		finally {
			inFlight.remove(sourceStopId, mine);
		}
	}

	private static ArrivalSnapshot join(CompletableFuture<ArrivalSnapshot> running) {
		try {
			return running.join();
		}
		catch (CompletionException ex) {
			if (ex.getCause() instanceof RuntimeException cause) {
				throw cause;
			}
			throw ex;
		}
	}

	private record Cached(ArrivalSnapshot snapshot, Instant expiresAt) {
	}
}
