package io.github.minsdevs.jinjubus.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.minsdevs.jinjubus.support.MutableClock;
import tools.jackson.databind.json.JsonMapper;

/** MIN-61 호출 제한 창과 본문 크기 제한의 경계(길이를 알리지 않는 본문 포함). */
class RequestLimitsTest {

	private final MutableClock clock = new MutableClock(Instant.parse("2026-10-21T00:00:10Z"), ZoneId.of("Asia/Seoul"));

	@Test
	void limitResetsInTheNextMinuteAndKeysAreSeparate() {
		RateLimiter limiter = new RateLimiter(clock);
		for (int i = 0; i < 3; i++) {
			limiter.check("a", 3);
		}
		assertThatThrownBy(() -> limiter.check("a", 3)).isInstanceOfSatisfying(ApiException.class, ex -> {
			assertThat(ex.status().value()).isEqualTo(429);
			assertThat(ex.retryAfterSeconds()).isEqualTo(50);
		});
		limiter.check("b", 3);

		clock.advance(Duration.ofSeconds(50));
		limiter.check("a", 3);
	}

	@Test
	void declaredLengthOverLimitIsRejectedWithoutReading() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/rides");
		request.setContent("x".repeat(101).getBytes(StandardCharsets.UTF_8));
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		new RequestSizeFilter(100, JsonMapper.builder().build()).doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getContentAsString()).contains("VALIDATION_ERROR").doesNotContain("xxxx");
		assertThat(chain.getRequest()).as("다음 단계로 넘기지 않음").isNull();
	}

	@Test
	void undeclaredLengthFailsWhileReadingPastLimit() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/rides") {

			@Override
			public long getContentLengthLong() {
				return -1;
			}
		};
		request.setContent("x".repeat(101).getBytes(StandardCharsets.UTF_8));
		MockFilterChain chain = new MockFilterChain();

		new RequestSizeFilter(100, JsonMapper.builder().build()).doFilter(request, new MockHttpServletResponse(), chain);

		HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
		assertThatThrownBy(() -> passed.getInputStream().readAllBytes()).isInstanceOf(IOException.class);
	}

	@Test
	void bodyWithinLimitPassesUnchanged() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/rides");
		request.setContent("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
		MockFilterChain chain = new MockFilterChain();

		new RequestSizeFilter(100, JsonMapper.builder().build()).doFilter(request, new MockHttpServletResponse(), chain);

		assertThat(((HttpServletRequest) chain.getRequest()).getInputStream().readAllBytes())
			.isEqualTo("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
	}
}
