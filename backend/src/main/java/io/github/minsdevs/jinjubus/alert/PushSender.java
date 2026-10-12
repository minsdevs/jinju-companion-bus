package io.github.minsdevs.jinjubus.alert;

import java.util.Map;

/**
 * 푸시 발송 경계. 결과는 "제공자가 접수했는지"이며 기기 수신 확인이 아니다.
 */
public interface PushSender {

	SendResult send(String expoPushToken, PushMessage message);

	record PushMessage(String title, String body, Map<String, Object> data) {
	}

	/**
	 * @param accepted 제공자가 접수함(Expo ticket ok)
	 * @param ticketId 접수 ID(receipt 조회용)
	 * @param errorCode 실패 코드. 토큰·메시지 원문은 넣지 않는다
	 * @param retryable 같은 내용을 다시 보내 볼 만한 일시적 실패인지
	 * @param deviceGone 기기 토큰이 더 이상 유효하지 않음(DeviceNotRegistered)
	 */
	record SendResult(boolean accepted, String ticketId, String errorCode, boolean retryable, boolean deviceGone) {

		static SendResult ok(String ticketId) {
			return new SendResult(true, ticketId, null, false, false);
		}

		static SendResult failed(String errorCode, boolean retryable) {
			return new SendResult(false, null, errorCode, retryable, false);
		}

		static SendResult deviceNotRegistered() {
			return new SendResult(false, null, "DeviceNotRegistered", false, true);
		}
	}
}
