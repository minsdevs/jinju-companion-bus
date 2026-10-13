package io.github.minsdevs.jinjubus.alert;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 하차 알림 발송 설정(MIN-47).
 *
 * @param expoEnabled true일 때만 Expo로 실제 발송한다. 기본 false(실제 발송·기기 수신 확인은 MIN-59).
 * 꺼져 있으면 발송 기록은 FAILED/PUSH_DISABLED로 남고 다시 보내지 않는다.
 * @param expoUrl Expo 푸시 발송 주소
 * @param expoAccessToken Expo 접근 토큰(선택, 환경변수 EXPO_ACCESS_TOKEN). 로그에 남기지 않는다.
 * @param maxAttempts 일시적 실패를 포함한 최대 발송 요청 횟수
 * @param retryEnabled 실패 재시도 스케줄러 사용 여부. 진행 정보 수집(MIN-57) 연결 전에는 기본 false
 * @param retryDelay 재시도 스케줄러 간격
 */
@ConfigurationProperties("jinjubus.push")
public record PushProperties(@DefaultValue("false") boolean expoEnabled,
		@DefaultValue("https://exp.host/--/api/v2/push/send") String expoUrl, String expoAccessToken,
		@DefaultValue("3") int maxAttempts, @DefaultValue("false") boolean retryEnabled,
		@DefaultValue("PT30S") Duration retryDelay) {
}
