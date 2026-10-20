package io.github.minsdevs.jinjubus.common;

import java.time.Clock;
import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * 키별 1분 고정 창 호출 수 제한(MIN-61). 서버 한 대의 메모리에만 두며 재시작하면 초기화된다(현재 배포는 서버 1대).
 * 키에는 설치 ID·접속 주소만 쓰고 토큰은 쓰지 않는다.
 */
@Component
public class RateLimiter {

	private static final long WINDOW_MILLIS = Duration.ofMinutes(1).toMillis();

	/** 창이 끝난 키를 정리하는 기준 크기. 그 전까지는 정리하지 않는다. */
	private static final int PRUNE_AT = 10_000;

	private final Clock clock;

	private final Map<String, Window> windows = new ConcurrentHashMap<>();

	RateLimiter(Clock clock) {
		this.clock = clock;
	}

	/**
	 * @throws ApiException 429 RATE_LIMITED(Retry-After = 창이 끝날 때까지 남은 초)
	 */
	public void check(String key, int perMinute) {
		long now = clock.millis();
		long windowStart = now - Math.floorMod(now, WINDOW_MILLIS);
		Window window = windows.compute(key,
				(k, w) -> w == null || w.start() != windowStart ? new Window(windowStart, 1) : w.increment());
		if (window.count() > perMinute) {
			long retryAfter = Math.max(1, (windowStart + WINDOW_MILLIS - now + 999) / 1000);
			throw ApiException.rateLimited(retryAfter);
		}
		if (windows.size() > PRUNE_AT) {
			prune(windowStart);
		}
	}

	private void prune(long currentWindow) {
		for (Iterator<Window> it = windows.values().iterator(); it.hasNext();) {
			if (it.next().start() < currentWindow) {
				it.remove();
			}
		}
	}

	private record Window(long start, int count) {

		Window increment() {
			return new Window(start, count + 1);
		}
	}
}
