package io.github.minsdevs.jinjubus.common;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 공통 오류 응답 본문. 코드 목록은 backend/docs/API_CONTRACT.md 참고.
 * fieldErrors는 VALIDATION_ERROR일 때만 내보낸다.
 */
public record ApiError(String code, String message, @JsonInclude(JsonInclude.Include.NON_NULL) List<FieldError> fieldErrors) {

	public ApiError(String code, String message) {
		this(code, message, null);
	}

	public record FieldError(String field, String reason) {
	}
}
