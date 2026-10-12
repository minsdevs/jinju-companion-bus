package io.github.minsdevs.jinjubus.transit;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 조회 API의 데이터 설정.
 *
 * @param sourceMode 이 서버가 내보내는 데이터 종류. LIVE 실시간 adapter(MIN-52) 전에는 DEMO.
 * 정류장·노선·차량 조회는 이 종류의 행만 본다(LIVE와 DEMO를 한 화면에 섞지 않음).
 * @param staleAfter 관측 시각이 이보다 오래되면 STALE. 미정(MIN-43)이라 기본값이 없고,
 * 비어 있으면 관측 시각이 있어도 FRESH/STALE을 판정하지 않고 UNKNOWN으로 둔다.
 */
@ConfigurationProperties("jinjubus.data")
public record DataProperties(@DefaultValue("DEMO") SourceMode sourceMode, Duration staleAfter) {
}
