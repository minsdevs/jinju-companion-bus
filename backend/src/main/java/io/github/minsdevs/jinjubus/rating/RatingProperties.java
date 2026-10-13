package io.github.minsdevs.jinjubus.rating;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param halfLifeDays 최근 평가 가중치 반감기(일). 검증된 값이 아닌 초기 정책 7일이며 MIN-60에서 검토한다.
 * @param policyVersion 집계 정책 이름. 반감기·최소 건수·기간을 바꾸면 함께 올린다(MIN-60 비교·기록용).
 */
@ConfigurationProperties("jinjubus.rating")
public record RatingProperties(@DefaultValue("7") double halfLifeDays,
		@DefaultValue(RatingProperties.DEFAULT_POLICY_VERSION) String policyVersion) {

	/** 반감기 7일·최소 5건·최근 30일 초기 정책. */
	public static final String DEFAULT_POLICY_VERSION = "weighted-halflife7-min5-30d-v1";
}
