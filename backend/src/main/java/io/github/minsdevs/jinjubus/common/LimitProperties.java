package io.github.minsdevs.jinjubus.common;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 최소 호출 제한과 요청 본문 크기 제한(MIN-61). 남용·실수 반복을 막는 초기 보호값이며 사용량을 측정해 정한 운영 값이 아니다.
 * 429는 계약에 선언된 설치 등록·도착 조회에만 쓴다.
 *
 * @param registrationsPerMinute 접속 주소 하나가 1분에 할 수 있는 설치 등록 수. 앱은 첫 실행·재설치 때만 등록한다
 * @param arrivalsPerMinute 설치 하나가 1분에 할 수 있는 도착 조회 수. 앱은 자동 반복 조회를 하지 않는다(사용자 새로고침)
 * @param maxRequestBytes 요청 본문 최대 크기. 가장 큰 정상 본문(평가·기타 글 100자)도 1KB 안쪽이다
 */
@ConfigurationProperties("jinjubus.limits")
public record LimitProperties(@DefaultValue("10") int registrationsPerMinute, @DefaultValue("60") int arrivalsPerMinute,
		@DefaultValue("16384") int maxRequestBytes) {
}
