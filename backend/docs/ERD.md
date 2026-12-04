# DB 구조 (ERD)

PostgreSQL `jinjubus` 스키마의 구조입니다. 실제 정의는 Flyway migration이 원본입니다.

| migration | 내용 |
| --- | --- |
| [`V1__initial_schema.sql`](../src/main/resources/db/migration/V1__initial_schema.sql) | 설치·노선·정류장·차량·탑승·평가·푸시·알림 테이블 |
| [`V2__notification_retry.sql`](../src/main/resources/db/migration/V2__notification_retry.sql) | 알림 재시도 횟수와 마지막 시도 시각 |
| [`V3__rating_reasons.sql`](../src/main/resources/db/migration/V3__rating_reasons.sql), [`V4__rating_reasons_final.sql`](../src/main/resources/db/migration/V4__rating_reasons_final.sql) | 낮은 점수 사유 확정(친절·청결·안전운전·안내·기타) |
| [`afterMigrate.sql`](../src/main/resources/db/migration/afterMigrate.sql) | 앱 역할의 직접 접근 권한 회수, RLS |

이미 적용한 migration은 고치지 않고 다음 번호(`V5__설명.sql`)를 추가합니다. 쉬운 설명과 실제 예시는 [서버 설계 설명 §4](HANDOVER.md#4-db-구조-erd)에 있습니다.

## 관계도

```mermaid
erDiagram
    installation ||--o{ ride : "소유"
    installation ||--o| push_device : "푸시 토큰"
    route ||--o{ route_stop : "통과 순서"
    stop ||--o{ route_stop : ""
    route ||--o{ ride : ""
    route_stop ||--o{ ride : "탑승 / 목적지"
    vehicle |o--o{ ride : "확인된 차량"
    ride ||--o| rating : "완료 후 1회"
    rating ||--o{ rating_reason_selection : ""
    rating_reason ||--o{ rating_reason_selection : ""
    ride ||--o{ notification_delivery : "2·1 정류장 전"
```

## 테이블

모두 `jinjubus` 스키마에 있습니다.

| 테이블 | 내용 | 핵심 제약 |
| --- | --- | --- |
| installation | 익명 설치. 토큰 원문 없이 SHA-256 해시만 | token_hash UNIQUE·32바이트, revoked_at이면 인증 거부 |
| route / stop / vehicle | 원천 노선·정류장·차량 | (source_mode, 원천 ID) UNIQUE. LIVE/DEMO를 같은 표에서 구분 |
| route_stop | 노선의 정류장 **통과 순서** | (route, direction, stop_sequence) UNIQUE. 같은 정류장 재방문은 순서가 달라 구별 |
| ride | 탑승(RideSession) | 아래 Ride 규칙 |
| rating_reason | 낮은 점수 사유 코드·문구 | 사용 중: `FRIENDLY`·`CLEAN`·`DRIVING`·`GUIDE`·`OTHER`. 이전 사유는 `active=false`로 보존 |
| rating | 평가 | ride_id UNIQUE(1회), score 1~5, 기타 글 100자·공백만/제어문자 금지, 공개 자격(`public_eligible`)과 제외 이유가 서로 맞아야 함 |
| rating_reason_selection | 평가에 고른 사유 | (rating, reason) PK, 없는 사유 코드 거부 |
| push_device | 설치당 Expo 푸시 토큰 1개 | installation PK |
| notification_delivery | 하차 알림 발송 기록 | (ride, threshold) UNIQUE, threshold ∈ {1, 2}. `attempt_count`·`last_attempt_at`(V2)으로 재시도 관리 |

`ride.verification_method`에는 `NFC` 값이 있어 NFC 태그 확인을 추가할 때 테이블 하나(`nfc_tag`)만 더하면 됩니다.

## Ride 규칙

- 상태: `SELECTED → RIDING → COMPLETED`, `SELECTED → CANCELLED / EXPIRED`, `RIDING → CANCELLED`. 상태와 시각(boarded_at·ended_at)이 맞지 않으면 DB가 거부합니다.
- 탑승·목적지는 `stop`이 아니라 `route_stop`을 가리키고, (route_stop, route, direction)을 함께 참조해 **다른 노선·방향의 정류장을 섞을 수 없습니다.** "목적지가 탑승보다 뒤 순서"는 서버 코드에서 검사합니다.
- 설치당 진행 중(SELECTED·RIDING) Ride는 1개(부분 UNIQUE 인덱스). 앱 재실행 시 이것을 복구합니다.
- 생성 멱등성: (installation, create_idempotency_key) UNIQUE + 요청 본문 해시. 같은 키·같은 본문 = 같은 Ride, 다른 본문 = 409.
- 차량 확인: `verification_method`(API_AUTO / USER_CONFIRM / NFC)와 `verification_result`(CONFIRMED / UNCERTAIN / UNMATCHED)를 따로 저장하며 둘 다 있거나 둘 다 없어야 합니다.
- GPS는 확인 방법이 아니라 보조 근거입니다. `gps_evidence`(NOT_CHECKED / SUPPORTS / CONTRADICTS / INCONCLUSIVE / UNAVAILABLE), 판정 시각, 거리·정확도(정수 m)만 저장합니다. **좌표·이동 경로는 저장하지 않습니다.**

## 접근 경계 (앱 직접 DB 접근 차단)

- 앱은 DB에 직접 접속하지 않고 Spring API만 호출합니다. DB 접속 정보는 서버 환경변수에만 있습니다.
- 테이블을 Supabase Data API가 기본 노출하는 `public`이 아닌 `jinjubus` 스키마에 둡니다.
- Flyway 콜백 [`afterMigrate.sql`](../src/main/resources/db/migration/afterMigrate.sql)이 migrate마다 `anon`·`authenticated` 역할의 jinjubus 권한을 모두 회수하고 모든 테이블에 RLS를 켭니다(정책 없음 → 서버 소유 역할 외 접근 불가).
- 테스트는 "새 객체 권한이 anon·authenticated에 자동 부여되는" 최악의 상태로 DB를 만든 뒤 migration 후 권한이 없는지 확인합니다(`SchemaMigrationTests`).
## 로그 제한

- 설치 토큰·푸시 토큰·기타 평가 글은 로그에 남기지 않습니다. 인증 거부 로그는 이유·메서드·경로만 남깁니다.
- SQL 파라미터 로그를 켜지 않습니다(`logging.level.org.springframework.jdbc`를 DEBUG/TRACE로 올리지 않기).
