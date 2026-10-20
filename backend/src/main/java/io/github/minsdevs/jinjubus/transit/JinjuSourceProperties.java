package io.github.minsdevs.jinjubus.transit;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 진주시 버스 원천(공공데이터포털 5310000/jinjubus) 연결 설정(MIN-57).
 *
 * @param baseUrl 원천 주소. 계정 승인 상세의 /jinjubus 경로(MIN-37)
 * @param serviceKey 공공데이터포털 인증키. 환경변수 JINJU_SERVICE_KEY로만 넣고 저장소·로그에 남기지 않는다.
 * 비어 있으면 LIVE 도착은 원천을 쓸 수 없음(504)이다.
 * @param requestTimeout 연결·응답을 기다리는 안전 상한. Data 수집 도구(jinju_probe.py)와 같은 20초이며
 * 운영 timeout으로 검증된 값이 아니다(MIN-43 운영 timeout은 미정).
 */
@ConfigurationProperties("jinjubus.source.jinju")
public record JinjuSourceProperties(@DefaultValue("https://apis.data.go.kr/5310000/jinjubus") String baseUrl,
		String serviceKey, @DefaultValue("PT20S") Duration requestTimeout) {
}
