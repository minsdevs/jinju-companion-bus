package io.github.minsdevs.jinjubus.common;

import java.util.List;

import org.springframework.http.HttpStatus;

/**
 * 계약의 ApiError로 바로 응답할 오류. ApiExceptionHandler가 상태 코드와 본문으로 바꾼다.
 */
public class ApiException extends RuntimeException {

	private final HttpStatus status;

	private final ApiError body;

	private final Long retryAfterSeconds;

	private ApiException(HttpStatus status, ApiError body, Long retryAfterSeconds) {
		super(body.code());
		this.status = status;
		this.body = body;
		this.retryAfterSeconds = retryAfterSeconds;
	}

	public static ApiException validation(String field, String reason) {
		return new ApiException(HttpStatus.BAD_REQUEST, new ApiError("VALIDATION_ERROR", "입력 값을 확인해 주세요.",
				List.of(new ApiError.FieldError(field, reason))), null);
	}

	/** 없는 자원. 다른 설치의 자원도 같은 응답으로 존재 여부를 숨긴다. */
	public static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, new ApiError("NOT_FOUND", "요청한 정보를 찾을 수 없습니다."), null);
	}

	/** 현재 상태에서 할 수 없음·진행 중 Ride 있음·같은 키 다른 본문·다른 내용 재평가. */
	public static ApiException conflict(String message) {
		return new ApiException(HttpStatus.CONFLICT, new ApiError("CONFLICT", message), null);
	}

	public static ApiException upstreamTimeout() {
		return new ApiException(HttpStatus.GATEWAY_TIMEOUT,
				new ApiError("UPSTREAM_TIMEOUT", "버스 정보를 불러오지 못했습니다."), null);
	}

	public static ApiException rateLimited(long retryAfterSeconds) {
		return new ApiException(HttpStatus.TOO_MANY_REQUESTS,
				new ApiError("RATE_LIMITED", "잠시 후 다시 시도해 주세요."), retryAfterSeconds);
	}

	public HttpStatus status() {
		return status;
	}

	public ApiError body() {
		return body;
	}

	public Long retryAfterSeconds() {
		return retryAfterSeconds;
	}
}
