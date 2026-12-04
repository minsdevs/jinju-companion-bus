-- 사유 목록 확정(사용자 결정): 친절·청결·안전운전·안내 + 기타.
-- 혼잡·배차는 목록에서 빼되, 이미 저장된 선택을 깨지 않도록 비활성화만 한다.
UPDATE jinjubus.rating_reason SET active = false WHERE code IN ('CROWDED', 'INTERVAL');

INSERT INTO jinjubus.rating_reason (code, label, allows_text, sort_order) VALUES
	('FRIENDLY', '기사님이 불친절했어요', false, 10),
	('CLEAN',    '차 안이 지저분했어요',   false, 20),
	('DRIVING',  '운전이 거칠었어요',      false, 30),
	('GUIDE',    '안내 방송이 부족했어요', false, 40)
ON CONFLICT (code) DO UPDATE
	SET label = EXCLUDED.label, sort_order = EXCLUDED.sort_order, active = true;
