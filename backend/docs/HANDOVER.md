# Backend 설명·인수 문서 · MIN-69

작성: 2026-10-27, 민석(backend) 요청으로 Claude Code AI가 main `b00aefc` 코드·테스트를 읽고 작성. 이 문서는 새 기능을 설명하지 않고, 지금 main에 있는 코드와 테스트만 근거로 씁니다. 버전·백업/복구·알려진 한계는 [RC_MANIFEST.md](RC_MANIFEST.md)에 있습니다.

## 1. 한 장 요약

앱 → **Spring Boot 4 API(Java 21)** → **PostgreSQL**(`jinjubus` 스키마, Flyway V1·V2). 앱은 DB에 직접 붙지 않고 계약에 있는 API(경로 17개·요청 18종)만 씁니다. 로그인 없이 앱 설치마다 익명 토큰을 한 번 발급하고, DB에는 토큰의 SHA-256 해시만 저장합니다.

| 문서 | 내용 |
| --- | --- |
| [`contracts/openapi.yaml`](../../contracts/openapi.yaml) | API 계약 원본(v1.0.0). 계약 테스트가 서버 응답과 예시를 대조 |
| [API_CONTRACT.md](API_CONTRACT.md) | 계약 읽는 법, 이슈별 동작 규칙, 미확정 값 |
| [ERD.md](ERD.md) | 표 11개(+ Flyway 기록 표)와 제약 |
| [RC_MANIFEST.md](RC_MANIFEST.md) | 고정 버전, 시험 DB 백업/복구, 되돌리는 법 |

## 2. 핵심 설계 3가지 (왜 이렇게 했나)

### ① 탑승·목적지는 "정류장"이 아니라 "노선의 몇 번째 정류장"을 가리킨다

- **무엇:** `ride.boarding_route_stop_id`·`destination_route_stop_id`가 `route_stop`(노선·방향·순서)을 가리키고, DB 외래키가 (route_stop, route, direction)을 함께 묶습니다([V1](../src/main/resources/db/migration/V1__initial_schema.sql)).
- **왜:** 진주시청처럼 같은 이름의 정류장이 길 양쪽에 있고, 한 노선이 같은 정류장을 두 번 지나기도 합니다(Data MIN-44: 정류장 111·경유 121). 정류장 ID만 쓰면 반대 방향 정류장이나 앞 순서가 목적지로 섞입니다.
- **근거 테스트:** `SchemaMigrationTests.rideRejectsStopFromAnotherRoute`, `StaticSeedApiTests`(반대편 구분·이후 정류장만 목적지).

### ② 상태 변경은 "지금 상태가 허용될 때만" 한 번의 UPDATE로, 생성은 멱등 키로

- **무엇:** `SELECTED → RIDING → COMPLETED`, 취소·만료. [`RideRepository`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideRepository.java)의 UPDATE마다 `WHERE id = :ride AND installation_id = :installation AND status = '<허용 상태>'`가 붙어 있습니다. 같은 요청을 다시 보내면 이미 그 상태이므로 200, 허용되지 않은 전이는 409입니다. Ride 생성은 (설치, `Idempotency-Key`) UNIQUE + 요청 본문 해시라 같은 키·같은 본문은 같은 Ride, 다른 본문은 409입니다. 설치당 진행 중 Ride는 부분 UNIQUE 인덱스로 1개입니다.
- **왜:** 버스 안에서는 통신이 자주 끊겨 앱이 같은 요청을 다시 보냅니다. 재전송이 새 Ride나 두 번째 하차를 만들면 평가가 중복됩니다. 잠금 없이 DB 한 문장으로 처리해 동시 요청도 한 번만 적용됩니다.
- **소유권:** 모든 조회·변경에 `installation_id = :installation`이 함께 들어가 다른 설치의 Ride는 "없음"(404)으로 보입니다. 존재 여부도 알려주지 않습니다.
- **근거 테스트:** `RideApiTests`, `SecurityChecksTests.otherInstallationCannotReadChangeOrRateRide`, `LoadChecksTests.duplicateSubmissionsAtOnceStoreOneRideAndOneRating`, `BackupRestoreTests`(DB 연결이 끊긴 뒤 재전송해도 1건).

### ③ 공개 평가는 "확인된 차량을 실제로 탄 기록"만, 최근 평가에 더 큰 가중치

- **무엇:** 하차 완료(COMPLETED)한 Ride만 1회 평가합니다(`rating.ride_id` UNIQUE, `ON CONFLICT DO NOTHING`). 같은 내용 재전송 200, 다른 내용 409. DEMO 평가(`DEMO_DATA`)와 차량이 CONFIRMED가 아닌 평가(`VEHICLE_NOT_CONFIRMED`)는 저장하지만 공개 점수에서 뺍니다.
- **계산** ([`RatingReadService.weightedScore`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingReadService.java)): 최근 30일(경계 포함) 공개 자격 평가가 5건 이상일 때만 점수를 보여주고, 점수 = Σ(별점 × w) / Σw, w = 2^(−경과일/7), 소수 첫째 자리 반올림(HALF_UP). 정책 이름 `weighted-halflife7-min5-30d-v1`.
- **손계산 예시:** 5점(오늘)·5점(3일 전)·4점(7일 전)·2점(14일 전)·3점(21일 전) → 가중치 1·0.743·0.5·0.25·0.125 → 점수 **4.4** (단순 평균이면 3.8). 오래된 낮은 점수보다 최근 평가가 더 반영됩니다.
- **왜:** 엉뚱한 차량에 평가가 붙으면 앱의 핵심 가치(다음 사람이 차량을 고르는 근거)가 무너집니다. 실시간 데이터로는 차량을 확정할 수 없어서(Data G1 FAIL_FOR_LIVE) 지금은 LIVE 평가도 공개되지 않고, DEMO로만 전체 흐름을 보여줍니다. 7일 반감기·5건은 검증된 최적값이 아닌 초기 정책이며 Data MIN-60이 경계 20사례·손계산 6사례로 계산만 확인했습니다.
- **근거 테스트:** `RatingApiTests`, `RatingPolicyCasesTest`, `RatingSyntheticCasesTests`([`weighted-score-cases.json`](../src/test/resources/rating/weighted-score-cases.json), `data/fixtures/min60-synthetic.json`).

## 3. 탑승 상태도

```mermaid
stateDiagram-v2
    [*] --> SELECTED: POST /rides (Idempotency-Key)
    SELECTED --> RIDING: board (USER_CONFIRM)
    SELECTED --> CANCELLED: cancel
    SELECTED --> EXPIRED: 선택 만료(설정 시에만, 기본 없음)
    RIDING --> COMPLETED: complete (중간 하차 포함)
    RIDING --> CANCELLED: cancel
    COMPLETED --> [*]: 평가 1회 가능
```

목적지를 지나거나 차량 정보가 사라져도 서버가 자동으로 끝내지 않습니다. 끝내는 것은 항상 사용자입니다. 하차 알림은 RIDING이고 진행 정보가 FRESH일 때 남은 2정류장·1정류장에서 각각 한 번((ride, 기준) UNIQUE)이며, 지금은 DEMO에서만 진행 정보가 있습니다.

## 4. 기타 보안·개인정보 규칙

- GPS는 차량 확인 방법이 아니라 보조 근거입니다. 판정 결과·거리·정확도(정수 m)만 저장하고 **좌표·이동 경로는 저장하지 않습니다.** 가깝다는 이유만으로 CONFIRMED로 올리지 않습니다.
- 앱이 보낸 차량은 서버가 원천 도착 정보에서 같은 노선·방향·탑승 위치의 CONFIRMED 후보로 다시 확인될 때만 저장합니다.
- 설치 토큰·푸시 토큰·기타 평가 글은 로그에 남기지 않습니다(`SecurityChecksTests.tokensAndPushTokensNeverAppearInLogs`). `anon`·`authenticated` 역할 권한 회수 + 모든 표 RLS(`afterMigrate.sql`).
- 남용 방지: 설치 등록 접속 주소별 1분 10회, 도착 조회 설치별 1분 60회(429), 요청 본문 16KB(400). 초기 보호값입니다.

## 5. 직접 기여 PR (backend, 모두 main 병합)

| PR | 이슈 | 내용 |
| --- | --- | --- |
| #5 | MIN-36 | 서버 실행·health·앱 연결 규칙 |
| #6 · #12 | MIN-40 | DB 구조·설치 토큰·API 계약 v1 |
| #19 · #28 | MIN-45 | 정류장·노선·도착·평가 요약 조회, MIN-44 실제 정적 seed 적용 |
| #20 · #22 | MIN-47 | 푸시 토큰, 하차 알림 발송·중복 방지·재시도 |
| #21 | MIN-49 | 탑승 선택·확인·하차·취소·복구 |
| #23 · #35 | MIN-53 | 평가 저장·중복 방지·공개 자격, MIN-60 경계 사례 대조 |
| #57 | MIN-57 | 진주 도착 원천 연결, DEMO 진행 정보 → 하차 알림 |
| #58 | MIN-61 | 호출·본문 크기 제한, 보안·부하 점검, Freeze |
| #62 | MIN-65 | 시험 DB 백업/복구·재연결 회귀, RC 고정 목록 |

코드는 민석의 요청으로 AI(Claude Code)가 작성·실행했습니다. 각 PR 본문에 실제로 실행한 검사와 미확인 항목이 있습니다.

## 6. 다른 사람이 직접 재현하는 순서

Docker를 켜고 `backend/`에서 실행합니다(Windows는 `gradlew.bat`).

1. `./gradlew test` → 전체 통과(2026-10-27 macOS 245개).
2. `./gradlew bootTestRun` → `curl -i http://localhost:8080/health`가 200 `UP`.
3. [README.md](../README.md)의 curl 1~17번으로 설치 → 검색 → 도착 → 선택 → 탑승 → 하차 → 평가. 시연 순서는 시연100 방향 0 → 시연 대학 앞 → DEMO-V1 → 목적지 시연 역.
4. 같은 평가를 다시 보내면 200, 내용을 바꾸면 409. 다른 토큰으로 같은 Ride를 조회하면 404.
5. 시험 DB 복구: `./gradlew test --tests "*BackupRestoreTests"`, 사람이 하는 dump/restore 명령은 [RC_MANIFEST.md §3](RC_MANIFEST.md#3-시험-db-backup복구-1027).

## 7. 검증 한계 (발표·인수 때 구분해서 말할 것)

- 실시간 차량 확정 불가(G1 FAIL_FOR_LIVE): LIVE는 진행 정보·하차 알림이 없고 평가는 공개 제외. 시연은 DEMO.
- 실제 Supabase 운영 DB 적용·백업, 실기기 원격 푸시 수신, 실차 탑승 서버 확인은 하지 않았습니다.
- 운영 조회 주기·캐시 유지·만료 시간·GPS 기준은 근거가 없어 비워 두었습니다(MIN-43·48).
- 응답 시간 p95 7~9ms는 로컬 stub 조건의 값이며 운영 성능이 아닙니다(MIN-61).
- DB 장애 시 500 본문 형식·최대 30초 대기(RC_MANIFEST §5, P1).

## 8. 10/30 최종 확인 (MIN-69 남은 일)

Platform의 RC 판정(MIN-68)이 끝난 뒤 진행합니다.

- [ ] 최종 앱 빌드로 API·DB·평가 흐름 확인, RC_MANIFEST의 jar·계약·migration 값과 최종 버전 대조
- [ ] 제출 링크 접근, 서버/DB 복구 자료, 미해결 P1 목록 확인 후 MIN-72에 전달
