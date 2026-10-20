package io.github.minsdevs.jinjubus.common;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class RequestLimitConfig {

	/** 인증보다 먼저 본문 크기를 본다. 경로 매칭은 AuthConfig와 같은 /api/*. */
	@Bean
	FilterRegistrationBean<RequestSizeFilter> requestSizeFilter(LimitProperties limits, JsonMapper json) {
		var registration = new FilterRegistrationBean<>(new RequestSizeFilter(limits.maxRequestBytes(), json));
		registration.addUrlPatterns("/api/*");
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
		return registration;
	}
}
