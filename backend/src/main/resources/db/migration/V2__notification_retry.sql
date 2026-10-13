-- MIN-47 · 하차 알림 재시도 기록. 일시적인 발송 실패는 Ride가 RIDING인 동안 최대 횟수까지 다시 보낸다.
-- attempt_count = Expo에 발송을 요청한 횟수(접수 성공·실패 모두 포함). 기기 수신 여부가 아니다.
ALTER TABLE jinjubus.notification_delivery
	ADD COLUMN attempt_count smallint NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
	ADD COLUMN last_attempt_at timestamptz;
