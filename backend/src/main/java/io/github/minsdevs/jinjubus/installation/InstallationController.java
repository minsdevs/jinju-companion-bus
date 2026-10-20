package io.github.minsdevs.jinjubus.installation;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.auth.InstallationTokenFilter;
import io.github.minsdevs.jinjubus.common.LimitProperties;
import io.github.minsdevs.jinjubus.common.RateLimiter;

/**
 * 익명 설치 등록. 인증 없이 호출할 수 있는 유일한 API다(InstallationTokenFilter 예외).
 * 토큰 원문은 이 응답에서 한 번만 내보내고 저장·로그에 남기지 않는다.
 * 접속 주소별 1분 등록 수를 제한한다(MIN-61, 429 RATE_LIMITED). 주소는 제한 판단에만 쓰고 저장하지 않는다.
 */
@RestController
class InstallationController {

	private final InstallationRepository installations;

	private final RateLimiter limiter;

	private final LimitProperties limits;

	InstallationController(InstallationRepository installations, RateLimiter limiter, LimitProperties limits) {
		this.installations = installations;
		this.limiter = limiter;
		this.limits = limits;
	}

	@PostMapping(InstallationTokenFilter.REGISTRATION_PATH)
	ResponseEntity<InstallationCreated> register(HttpServletRequest request) {
		limiter.check("registration:" + request.getRemoteAddr(), limits.registrationsPerMinute());
		String token = InstallationTokens.generate();
		var installation = installations.create(InstallationTokens.hash(token));
		return ResponseEntity.status(HttpStatus.CREATED)
			.cacheControl(CacheControl.noStore())
			.body(new InstallationCreated(installation.id(), token, installation.createdAt()));
	}

	record InstallationCreated(UUID installationId, String token, OffsetDateTime createdAt) {
	}
}
