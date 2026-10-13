package io.github.minsdevs.jinjubus.common;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * API 오류를 계약의 ApiError 본문으로 바꾼다. 없는 경로의 404 등 나머지는 Spring 기본 처리를 따른다.
 */
@RestControllerAdvice
class ApiExceptionHandler {

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ApiError> handle(ApiException ex) {
		var response = ResponseEntity.status(ex.status());
		if (ex.retryAfterSeconds() != null) {
			response.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds()));
		}
		return response.body(ex.body());
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	ResponseEntity<ApiError> missingParameter(MissingServletRequestParameterException ex) {
		return handle(ApiException.validation(ex.getParameterName(), "필수 값입니다."));
	}

	/** JSON 형식 오류·타입 불일치 본문. 본문 내용은 응답·로그에 되돌려 보내지 않는다. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<ApiError> unreadableBody(HttpMessageNotReadableException ex) {
		return handle(ApiException.validation("body", "요청 본문 형식이 올바르지 않습니다."));
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException ex) {
		return handle(ApiException.validation(ex.getName(), "형식이 올바르지 않습니다."));
	}
}
