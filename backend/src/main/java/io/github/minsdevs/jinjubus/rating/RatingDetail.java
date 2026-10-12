package io.github.minsdevs.jinjubus.rating;

import java.util.List;

/** 평가 상세. 사유별 건수만 공개하고 기타 자유글은 내보내지 않는다. */
public record RatingDetail(RatingSummary summary, List<ReasonCount> reasonCounts) {

	public record ReasonCount(String code, String label, int count) {
	}
}
