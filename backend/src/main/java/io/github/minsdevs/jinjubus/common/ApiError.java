package io.github.minsdevs.jinjubus.common;

/**
 * 공통 오류 응답 본문. 코드 목록은 backend/docs/API_DRAFT.md 참고(DRAFT, MIN-40에서 확정).
 */
public record ApiError(String code, String message) {
}
