-- 아쉬웠던 점 사유를 늘린다(사용자 요청). '기타'는 마지막 순서로 유지한다.
INSERT INTO jinjubus.rating_reason (code, label, allows_text, sort_order) VALUES
	('CROWDED',  '차가 붐볐어요',            false, 10),
	('INTERVAL', '배차 간격이 길었어요',      false, 20),
	('DRIVING',  '운전이 거칠었어요',         false, 30),
	('CLEAN',    '차 안이 지저분했어요',      false, 40),
	('GUIDE',    '안내 방송이 부족했어요',    false, 50)
ON CONFLICT (code) DO UPDATE SET label = EXCLUDED.label, sort_order = EXCLUDED.sort_order, active = true;
