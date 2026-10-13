package io.github.minsdevs.jinjubus.ride;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * GPS 보조 근거 판정 기준. 미정(MIN-48·MIN-52)이라 기본값이 없다. 둘 중 하나라도 비어 있으면
 * 위치를 받아도 SUPPORTS/CONTRADICTS로 판정하지 않고 INCONCLUSIVE로 남긴다.
 *
 * @param evidenceMaxDistanceM 탑승 정류장과 이 거리(m) 안이면 SUPPORTS, 밖이면 CONTRADICTS
 * @param maxAccuracyM 위치 정확도가 이보다 나쁘면(큰 값) 판정하지 않음
 */
@ConfigurationProperties("jinjubus.gps")
public record GpsProperties(Integer evidenceMaxDistanceM, Integer maxAccuracyM) {
}
