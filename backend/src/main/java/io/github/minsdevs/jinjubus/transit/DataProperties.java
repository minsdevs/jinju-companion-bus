package io.github.minsdevs.jinjubus.transit;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 조회 API의 데이터 설정.
 *
 * @param sourceMode 이 서버가 내보내는 데이터 종류. 기본 DEMO, LIVE는 진주 도착 원천(MIN-57).
 * 정류장·노선·차량 조회는 이 종류의 행만 본다(LIVE와 DEMO를 한 화면에 섞지 않음).
 * @param staleAfter 관측 시각이 이보다 오래되면 STALE. 미정(MIN-43)이라 기본값이 없고,
 * 비어 있으면 관측 시각이 있어도 FRESH/STALE을 판정하지 않고 UNKNOWN으로 둔다.
 * @param arrivalCacheTtl LIVE 도착 원천 결과를 정류장별로 재사용하는 시간(MIN-57). 운영 TTL은 미정(MIN-43)이라
 * 기본값이 없고, 비어 있으면 같은 정류장의 동시 요청만 한 번의 원천 호출로 묶는다.
 */
@ConfigurationProperties("jinjubus.data")
public record DataProperties(@DefaultValue("DEMO") SourceMode sourceMode, Duration staleAfter,
		Duration arrivalCacheTtl) {
}
