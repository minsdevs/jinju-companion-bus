package io.github.minsdevs.jinjubus.auth;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class AuthConfig {

	/**
	 * 경로 매칭은 서블릿 컨테이너가 디코딩·정규화한 경로로 하므로 %61pi 같은 우회 표기도 /api로 본다.
	 * "/api/*"는 "/api" 자체도 포함한다.
	 */
	@Bean
	FilterRegistrationBean<InstallationTokenFilter> installationTokenFilter(InstallationTokenVerifier verifier,
			JsonMapper jsonMapper) {
		var registration = new FilterRegistrationBean<>(new InstallationTokenFilter(verifier, jsonMapper));
		registration.addUrlPatterns("/api/*");
		return registration;
	}
}
