-- bootTestRun(demo 프로필) 전용 시연 데이터. 실제 노선·정류장·차량이 아니다(MIN-44 seed 전 계약 fixture).
-- 여러 번 실행해도 결과가 같다.
-- 노선 시연100 방향 0: 시연 대학 앞(북) → 시연 시장 → 시연 역
-- 노선 시연100 방향 1: 시연 역 → 시연 시장 → 시연 대학 앞(남, 같은 이름 반대편)
-- 노선 시연200 방향 0: 시연 대학 앞(북) → 시연 역

INSERT INTO jinjubus.stop (source_mode, source_stop_id, name, latitude, longitude) VALUES
	('DEMO', 'DEMO-S1', '시연 대학 앞', 35.15350, 128.09850),
	('DEMO', 'DEMO-S2', '시연 대학 앞', 35.15320, 128.09860),
	('DEMO', 'DEMO-S3', '시연 시장', 35.16000, 128.10000),
	('DEMO', 'DEMO-S4', '시연 역', 35.18000, 128.12000)
ON CONFLICT (source_mode, source_stop_id) DO NOTHING;

INSERT INTO jinjubus.route (source_mode, source_route_id, route_no, name) VALUES
	('DEMO', 'DEMO-R1', '시연100', NULL),
	('DEMO', 'DEMO-R2', '시연200', NULL)
ON CONFLICT (source_mode, source_route_id) DO NOTHING;

INSERT INTO jinjubus.route_stop (route_id, direction, stop_sequence, stop_id)
SELECT r.id, v.direction, v.seq, s.id
FROM (VALUES
	('DEMO-R1', '0', 1, 'DEMO-S1'), ('DEMO-R1', '0', 2, 'DEMO-S3'), ('DEMO-R1', '0', 3, 'DEMO-S4'),
	('DEMO-R1', '1', 1, 'DEMO-S4'), ('DEMO-R1', '1', 2, 'DEMO-S3'), ('DEMO-R1', '1', 3, 'DEMO-S2'),
	('DEMO-R2', '0', 1, 'DEMO-S1'), ('DEMO-R2', '0', 2, 'DEMO-S4')
) AS v (route, direction, seq, stop)
JOIN jinjubus.route r ON r.source_mode = 'DEMO' AND r.source_route_id = v.route
JOIN jinjubus.stop s ON s.source_mode = 'DEMO' AND s.source_stop_id = v.stop
ON CONFLICT (route_id, direction, stop_sequence) DO NOTHING;

INSERT INTO jinjubus.vehicle (source_mode, vehicle_no) VALUES ('DEMO', 'DEMO-V1'), ('DEMO', 'DEMO-V2')
ON CONFLICT (source_mode, vehicle_no) DO NOTHING;
