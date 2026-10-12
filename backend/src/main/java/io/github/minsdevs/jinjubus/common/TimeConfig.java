package io.github.minsdevs.jinjubus.common;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 서버 시각. 응답 시각은 Asia/Seoul 오프셋(+09:00)으로 내보낸다. 테스트는 고정 Clock으로 바꾼다.
 */
@Configuration(proxyBeanMethods = false)
class TimeConfig {

	@Bean
	Clock clock() {
		return Clock.system(ZoneId.of("Asia/Seoul"));
	}
}
