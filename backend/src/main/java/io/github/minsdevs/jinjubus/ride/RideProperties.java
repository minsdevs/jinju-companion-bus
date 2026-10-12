package io.github.minsdevs.jinjubus.ride;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param selectionExpiresAfter SELECTED가 EXPIRED 되는 시간. 미정(MIN-43)이라 기본값이 없고,
 * 비어 있으면 선택이 시간으로 만료되지 않는다(expiresAt null). 사용자는 취소로 끝낸다.
 */
@ConfigurationProperties("jinjubus.ride")
public record RideProperties(Duration selectionExpiresAfter) {
}
