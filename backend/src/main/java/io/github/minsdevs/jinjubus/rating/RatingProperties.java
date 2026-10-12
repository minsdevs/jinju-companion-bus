package io.github.minsdevs.jinjubus.rating;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param halfLifeDays 최근 평가 가중치 반감기(일). 검증된 값이 아닌 초기 정책 7일이며 MIN-60에서 검토한다.
 */
@ConfigurationProperties("jinjubus.rating")
public record RatingProperties(@DefaultValue("7") double halfLifeDays) {
}
