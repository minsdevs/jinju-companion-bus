package io.github.minsdevs.jinjubus.auth;

import java.io.IOException;
import java.util.Optional;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.minsdevs.jinjubus.common.ApiError;
import tools.jackson.databind.json.JsonMapper;

/**
 * "Authorization: Bearer <설치 토큰>"을 요구한다. 적용 경로(/api/*)는 AuthConfig에서 등록한다.
 * 토큰 형식(DRAFT): 서버가 발급한 32바이트 난수의 base64url(패딩 없음) 43자.
 * 토큰 값은 로그에 남기지 않는다.
 */
public class InstallationTokenFilter extends OncePerRequestFilter {

	public static final String INSTALLATION_ID_ATTRIBUTE = "installationId";

	/** 토큰 없이 허용하는 유일한 요청: POST 설치 등록. */
	public static final String REGISTRATION_PATH = "/api/v1/installations";

	private static final Logger log = LoggerFactory.getLogger(InstallationTokenFilter.class);

	private static final Pattern BEARER = Pattern.compile("^Bearer ([A-Za-z0-9_-]{43})$", Pattern.CASE_INSENSITIVE);

	private final InstallationTokenVerifier verifier;

	private final JsonMapper jsonMapper;

	public InstallationTokenFilter(InstallationTokenVerifier verifier, JsonMapper jsonMapper) {
		this.verifier = verifier;
		this.jsonMapper = jsonMapper;
	}

	/**
	 * 디코딩·정규화 전의 원래 URI가 정확히 같을 때만 예외로 둔다. 다르게 적은 경로는 그대로 검사한다.
	 */
	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		return "POST".equals(request.getMethod()) && REGISTRATION_PATH.equals(path);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || header.isBlank()) {
			reject(request, response, "missing", "인증 토큰이 필요합니다.");
			return;
		}
		var matcher = BEARER.matcher(header.strip());
		if (!matcher.matches()) {
			reject(request, response, "malformed", "인증 토큰 형식이 올바르지 않습니다.");
			return;
		}
		Optional<String> installationId = verifier.verify(matcher.group(1));
		if (installationId.isEmpty()) {
			reject(request, response, "unknown", "유효하지 않은 인증 토큰입니다.");
			return;
		}
		request.setAttribute(INSTALLATION_ID_ATTRIBUTE, installationId.get());
		chain.doFilter(request, response);
	}

	private void reject(HttpServletRequest request, HttpServletResponse response, String reason, String message)
			throws IOException {
		log.warn("Rejected API request: reason={} method={} path={}", reason, request.getMethod(),
				request.getServletPath());
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		jsonMapper.writeValue(response.getWriter(), new ApiError("UNAUTHORIZED", message));
	}
}
