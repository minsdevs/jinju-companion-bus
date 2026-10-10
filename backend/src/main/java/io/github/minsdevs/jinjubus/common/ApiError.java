package io.github.minsdevs.jinjubus.common;

/**
 * 공통 오류 응답 본문. 코드 목록은 backend/docs/API_CONTRACT.md 참고.
 */
public record ApiError(String code, String message) {
}
