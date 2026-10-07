-- MIN-40 · 초기 스키마 (v1)
-- 설명·관계도: backend/docs/ERD.md. 이미 적용된 migration은 고치지 말고 V2__...로 추가한다.
-- 모든 테이블은 jinjubus 스키마에 둔다. Supabase Data API가 기본 노출하는 public 스키마를 쓰지 않는다.
-- 원천(MIN-37) 필드 형식이 아직 확인되지 않아 source_* 값은 형식 제약 없이 text로 둔다.

-- 익명 설치 ----------------------------------------------------------------
-- 토큰 원문은 저장하지 않고 SHA-256 해시(32바이트)만 저장한다.
CREATE TABLE jinjubus.installation (
	id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
	token_hash  bytea       NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
	created_at  timestamptz NOT NULL DEFAULT now(),
	revoked_at  timestamptz
);

-- 노선·정류장·차량 (원천 데이터) ------------------------------------------
-- source_mode로 실제(LIVE)와 시연(DEMO) 데이터를 같은 테이블에서 구분한다.
CREATE TABLE jinjubus.route (
	id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
	source_mode     text   NOT NULL CHECK (source_mode IN ('LIVE', 'DEMO')),
	source_route_id text   NOT NULL,
	route_no        text   NOT NULL,
	name            text,
	UNIQUE (source_mode, source_route_id)
);

CREATE TABLE jinjubus.stop (
	id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
	source_mode    text   NOT NULL CHECK (source_mode IN ('LIVE', 'DEMO')),
	source_stop_id text   NOT NULL,
	name           text   NOT NULL,
	latitude       double precision CHECK (latitude BETWEEN -90 AND 90),
	longitude      double precision CHECK (longitude BETWEEN -180 AND 180),
	CHECK ((latitude IS NULL) = (longitude IS NULL)),
	UNIQUE (source_mode, source_stop_id)
);

CREATE INDEX stop_name_idx ON jinjubus.stop (name);

-- 노선의 정류장 "통과 순서". 같은 정류장을 한 노선에서 두 번 지나가도(순환·회차) 순서가 달라 구별된다.
-- 탑승·목적지는 stop이 아니라 이 행(route_stop.id)을 가리킨다.
-- direction은 원천 값을 그대로 둔다. 정규화 규칙은 Data MIN-44에서 확정한다.
CREATE TABLE jinjubus.route_stop (
	id            bigint  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
	route_id      bigint  NOT NULL REFERENCES jinjubus.route (id),
	direction     text    NOT NULL,
	stop_sequence integer NOT NULL CHECK (stop_sequence > 0),
	stop_id       bigint  NOT NULL REFERENCES jinjubus.stop (id),
	UNIQUE (route_id, direction, stop_sequence),
	-- ride가 (정류장, 노선, 방향)을 함께 참조해 다른 노선·방향의 정류장을 섞지 못하게 한다.
	UNIQUE (id, route_id, direction)
);

CREATE INDEX route_stop_stop_idx ON jinjubus.route_stop (stop_id);

-- 차량번호는 원천 응답 기준(MIN-37/39 확인 전). 노선을 바꿔 운행할 수 있어 route를 참조하지 않는다.
CREATE TABLE jinjubus.vehicle (
	id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
	source_mode text   NOT NULL CHECK (source_mode IN ('LIVE', 'DEMO')),
	vehicle_no  text   NOT NULL,
	UNIQUE (source_mode, vehicle_no)
);

-- 탑승 (RideSession) -------------------------------------------------------
-- 상태: SELECTED→RIDING→COMPLETED, SELECTED→CANCELLED/EXPIRED, RIDING→CANCELLED.
-- 차량 확인 방법(verification_method)과 결과(verification_result)는 분리한다.
-- GPS는 방법이 아니라 별도 근거(gps_*)이며 좌표·이동 경로는 저장하지 않는다.
CREATE TABLE jinjubus.ride (
	id                         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
	installation_id            uuid        NOT NULL REFERENCES jinjubus.installation (id),
	create_idempotency_key     uuid        NOT NULL,
	create_request_hash        bytea       NOT NULL CHECK (octet_length(create_request_hash) = 32),
	source_mode                text        NOT NULL CHECK (source_mode IN ('LIVE', 'DEMO')),
	route_id                   bigint      NOT NULL REFERENCES jinjubus.route (id),
	direction                  text        NOT NULL,
	boarding_route_stop_id     bigint      NOT NULL,
	destination_route_stop_id  bigint      NOT NULL,
	vehicle_id                 bigint      REFERENCES jinjubus.vehicle (id),
	status                     text        NOT NULL DEFAULT 'SELECTED'
		CHECK (status IN ('SELECTED', 'RIDING', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
	verification_method        text        CHECK (verification_method IN ('API_AUTO', 'USER_CONFIRM', 'NFC')),
	verification_result        text        CHECK (verification_result IN ('CONFIRMED', 'UNCERTAIN', 'UNMATCHED')),
	gps_evidence               text        NOT NULL DEFAULT 'NOT_CHECKED'
		CHECK (gps_evidence IN ('NOT_CHECKED', 'SUPPORTS', 'CONTRADICTS', 'INCONCLUSIVE', 'UNAVAILABLE')),
	gps_checked_at             timestamptz,
	gps_distance_m             integer     CHECK (gps_distance_m >= 0),
	gps_accuracy_m             integer     CHECK (gps_accuracy_m >= 0),
	created_at                 timestamptz NOT NULL DEFAULT now(),
	expires_at                 timestamptz,
	boarded_at                 timestamptz,
	ended_at                   timestamptz,
	updated_at                 timestamptz NOT NULL DEFAULT now(),
	UNIQUE (installation_id, create_idempotency_key),
	FOREIGN KEY (boarding_route_stop_id, route_id, direction)
		REFERENCES jinjubus.route_stop (id, route_id, direction),
	FOREIGN KEY (destination_route_stop_id, route_id, direction)
		REFERENCES jinjubus.route_stop (id, route_id, direction),
	-- 목적지가 탑승 정류장 "이후"인지는 순서 비교가 필요해 서버 코드에서 검사한다.
	CHECK (boarding_route_stop_id <> destination_route_stop_id),
	CHECK ((verification_method IS NULL) = (verification_result IS NULL)),
	CHECK ((gps_evidence = 'NOT_CHECKED') = (gps_checked_at IS NULL)),
	CHECK (gps_evidence IN ('SUPPORTS', 'CONTRADICTS', 'INCONCLUSIVE') OR gps_distance_m IS NULL),
	CHECK (
		(status = 'SELECTED'  AND boarded_at IS NULL     AND ended_at IS NULL) OR
		(status = 'RIDING'    AND boarded_at IS NOT NULL AND ended_at IS NULL) OR
		(status = 'COMPLETED' AND boarded_at IS NOT NULL AND ended_at IS NOT NULL) OR
		(status = 'CANCELLED' AND ended_at IS NOT NULL) OR
		(status = 'EXPIRED'   AND boarded_at IS NULL     AND ended_at IS NOT NULL)
	)
);

-- 설치당 진행 중(SELECTED/RIDING) Ride는 하나. 앱 재실행 시 이 하나를 복구한다.
CREATE UNIQUE INDEX ride_one_active_per_installation
	ON jinjubus.ride (installation_id) WHERE status IN ('SELECTED', 'RIDING');
CREATE INDEX ride_installation_idx ON jinjubus.ride (installation_id, created_at DESC);
CREATE INDEX ride_route_vehicle_idx ON jinjubus.ride (route_id, vehicle_id);

-- 평가 ----------------------------------------------------------------------
-- 사유 코드 목록. 화면 문구는 앱에 하드코딩하지 않고 GET /api/v1/rating-reasons로 받는다.
CREATE TABLE jinjubus.rating_reason (
	code        text    PRIMARY KEY CHECK (code ~ '^[A-Z][A-Z0-9_]{1,39}$'),
	label       text    NOT NULL,
	allows_text boolean NOT NULL DEFAULT false,
	active      boolean NOT NULL DEFAULT true,
	sort_order  integer NOT NULL DEFAULT 0
);

-- 정책으로 확정된 '기타'만 넣는다. 나머지 사유 목록은 결정 후 V2 이후 migration으로 추가한다.
INSERT INTO jinjubus.rating_reason (code, label, allows_text, sort_order)
VALUES ('OTHER', '기타', true, 1000);

-- 완료 Ride당 1회(UNIQUE ride_id). 1~4점 사유 필수·OTHER일 때만 글 허용은 서버 코드에서 검사한다.
-- other_text는 비공개 저장이며 공개 응답·로그에 내보내지 않는다.
CREATE TABLE jinjubus.rating (
	id               bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
	ride_id          uuid        NOT NULL UNIQUE REFERENCES jinjubus.ride (id),
	score            smallint    NOT NULL CHECK (score BETWEEN 1 AND 5),
	other_text       varchar(100)
		CHECK (other_text IS NULL OR (btrim(other_text) <> '' AND other_text !~ '[[:cntrl:]]')),
	public_eligible  boolean     NOT NULL,
	excluded_reason  text        CHECK (excluded_reason IN ('VEHICLE_NOT_CONFIRMED', 'DEMO_DATA')),
	created_at       timestamptz NOT NULL DEFAULT now(),
	CHECK (public_eligible = (excluded_reason IS NULL))
);

CREATE INDEX rating_created_idx ON jinjubus.rating (created_at);

CREATE TABLE jinjubus.rating_reason_selection (
	rating_id   bigint NOT NULL REFERENCES jinjubus.rating (id) ON DELETE CASCADE,
	reason_code text   NOT NULL REFERENCES jinjubus.rating_reason (code),
	PRIMARY KEY (rating_id, reason_code)
);

-- 서버 하차 알림 (MIN-47) --------------------------------------------------
-- 설치당 푸시 토큰 하나. 토큰 값은 로그에 남기지 않는다.
CREATE TABLE jinjubus.push_device (
	installation_id uuid        PRIMARY KEY REFERENCES jinjubus.installation (id),
	platform        text        NOT NULL CHECK (platform IN ('IOS', 'ANDROID')),
	expo_push_token text        NOT NULL,
	updated_at      timestamptz NOT NULL DEFAULT now(),
	invalidated_at  timestamptz
);

-- (ride, 남은 정류장 기준) 당 한 번만. 2→1을 건너뛰면 2는 SKIPPED로 남기고 1만 보낸다.
-- SENT는 Expo가 받았다는 뜻(ticket)이며 기기 수신 확인이 아니다. receipt는 따로 기록한다.
CREATE TABLE jinjubus.notification_delivery (
	id               bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
	ride_id          uuid        NOT NULL REFERENCES jinjubus.ride (id),
	threshold        smallint    NOT NULL CHECK (threshold IN (1, 2)),
	status           text        NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED')),
	expo_ticket_id   text,
	receipt_status   text        CHECK (receipt_status IN ('OK', 'ERROR')),
	error_code       text,
	created_at       timestamptz NOT NULL DEFAULT now(),
	sent_at          timestamptz,
	receipt_checked_at timestamptz,
	UNIQUE (ride_id, threshold)
);
