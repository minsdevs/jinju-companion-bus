package io.github.minsdevs.jinjubus.rating;

import java.math.BigDecimal;

/**
 * 차량(노선 기준) 평가 요약. score는 PUBLISHED일 때만 값이 있다(0점으로 채우지 않음).
 */
public record RatingSummary(String vehicleId, String routeId, DisplayState displayState, int publicCount,
		BigDecimal score, int minimumCount, int windowDays) {

	public enum DisplayState {
		NO_RATINGS, INSUFFICIENT, PUBLISHED
	}
}
