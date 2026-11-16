# Backend 출시 후보(RC) 고정 목록 · MIN-65

작성: 2026-10-27, 민석(backend) 요청으로 Claude Code AI가 실행·작성. 실제로 실행한 결과만 적고, 실행하지 않은 것은 "미실행"으로 적습니다.

2026-11-15 최종 대조(MIN-69): 아래 §1·§8의 sha256과 전체 테스트·백업/복구를 main `2c80d5c` 기준으로 다시 실행해 모두 같은 값이었습니다. 결과와 Docker만으로 따라 하는 복구 순서는 [HANDOVER.md §9·§10](HANDOVER.md#10-검사-기록-2026-11-15)에 있습니다.

## 1. 고정 버전

| 항목 | 값 |
| --- | --- |
| 서버 코드 기준 | main `5fac0e1` (MIN-61 Freeze 이후 `backend/src/main`·`contracts/` 변경 없음). 이 PR은 테스트·문서만 추가합니다. |
| API 계약 | `contracts/openapi.yaml` · OpenAPI 3.1.0 · 계약 버전 `1.0.0` · sha256 `28ea3159a43d552a6f4bf6e1bf1072e62f70e1705affa5ec4d1e9dc9a6696c37` |
| DB migration | `V1__initial_schema.sql` → `V2__notification_retry.sql`, 매 migrate 뒤 콜백 `afterMigrate.sql` (아래 표) |
| 평가 정책 | `weighted-halflife7-min5-30d-v1` (7일 반감기·5건부터 공개·최근 30일·HALF_UP) |
| 서버 실행 파일 | `./gradlew bootJar` → `build/libs/backend-0.0.1-SNAPSHOT.jar` · sha256 `c6e7bd4ed710a6d755522dcedc4d8e6ff87aa26c69650cc17907f035fac04d78` (Java 21 toolchain, 2회 빌드 동일) |
| 서버 이미지 | 없음. Docker 이미지·배포 서버를 만들지 않았고 시연은 맥북 로컬 실행입니다. 위 jar sha256을 이미지 SHA 대신 씁니다. |
| DEMO 데이터 | `src/test/resources/db/demo/R__demo_seed.sql` (bootTestRun 전용, 운영 migration 아님) |

| migration 파일 | Flyway checksum | sha256 |
| --- | --- | --- |
| `V1__initial_schema.sql` | `1731545787` | `32797e0b3f46e7f89002728d82508de674dbc2a7050757d4bb195e447ffcf90e` |
| `V2__notification_retry.sql` | `111444253` | `557f0585a7bee22e945b5b71681931880ea1863598e311b1534879c436a962f0` |
| `afterMigrate.sql` (콜백, 기록 없음) | - | `90e69e5995bc4d239483538ccd1fdecf7fc7311c5992c425df883caa454b2ec5` |

확인 명령(저장소 루트, macOS/Linux; Windows는 Git Bash에서 같은 명령):

```bash
git diff --stat 5fac0e1 -- backend/src/main contracts   # 출력 없음 = 서버 코드·계약 그대로
shasum -a 256 contracts/openapi.yaml backend/src/main/resources/db/migration/*
cd backend && ./gradlew bootJar && shasum -a 256 build/libs/backend-0.0.1-SNAPSHOT.jar
```

## 2. 전체 테스트 (10/26~27 계획분)

| 날짜·주체 | 명령 | 결과 |
| --- | --- | --- |
| 10/27 Claude Code AI, macOS·OrbStack Docker | `./gradlew test --rerun` (main `5fac0e1`) | 243개 통과, 실패 0 |
| 10/27 Claude Code AI, 같은 PC | `./gradlew test --rerun` (이 PR, 새 테스트 2개 포함) | 245개 통과, 실패 0 |
| 10/26 석환(Platform, MIN-68), Windows | `gradlew.bat test`, DEMO 웹 통합·504 장애·오프라인 복구·알림 API | PASS. CORS 오류는 문서 밖 연결 방식(8081→8080 직접)이라 서버 버그 아님으로 정정(MIN-65 댓글) |

범위별로 이미 있는 자동 테스트: API·계약(`OpenApiContractTests`·`ImplementedEndpointsContractTests`·`TransitApiTests`), DB 제약(`SchemaMigrationTests`·`MigrationRunTests`), 상태 전이(`RideApiTests`), 평가 경계(`RatingApiTests`·`RatingSyntheticCasesTests`·`RatingPolicyCasesTest`), 권한·소유권(`SecurityChecksTests`), 동시성·중복(`LoadChecksTests`), LIVE/DEMO 분리·원천 실패·설정 누락(`LiveSourceApiTests`·`JinjuArrivalClientTest`·`DefaultArrivalSourceTest`). 이번에 추가: `db/BackupRestoreTests`.

**P0(소유권 우회·중복 평가·데이터 손상) 0건.** Platform이 넘긴 서버 결함도 0건이라 이번 PR에 서버 코드 수정은 없습니다.

## 3. 시험 DB backup/복구 (10/27)

운영·Supabase DB는 건드리지 않았습니다. 대상은 Docker로 띄운 비운영 시험 DB뿐입니다.

### 자동 재현 (누구나, Docker만 있으면)

```bash
cd backend
./gradlew test --tests "*BackupRestoreTests"      # Windows: gradlew.bat test --tests "*BackupRestoreTests"
```

`BackupRestoreTests`가 하는 일: DEMO 흐름 2건(설치→선택→탑승→하차→평가) → `pg_dump -Fc --schema=jinjubus` → `DROP SCHEMA jinjubus CASCADE`(데이터 손실 흉내, 이 동안 API는 5xx) → `pg_restore` → 표 12개 행 수·내용 해시가 백업 전과 같음, Flyway validate 통과·추가 migration 0, RLS 유지 → 같은 토큰으로 기존 Ride `COMPLETED`·평가 같은 내용 재전송 200·다른 내용 409·다른 설치 404 → 새 흐름 정상.

### 수동 실행 결과 (2026-10-27, Claude Code AI)

시험용 PostgreSQL 17 컨테이너 + `bootJar`(DEMO seed·fixture 지정)로 실제 HTTP 흐름을 돌렸습니다.

| 단계 | 결과 |
| --- | --- |
| 흐름 5건(완료·평가 4, 탑승 중 1) 후 `pg_dump -Fc --schema=jinjubus` | 37,385 bytes |
| 새 DB `jinjubus_restore`에 `pg_restore --exit-on-error` | 종료 코드 0 |
| 표 12개 행 수·내용 md5 비교 | 모두 일치 |
| 복구 DB로 서버 시작 | `Successfully validated 4 migrations`, `No migration necessary`, health 200 |
| 기존 토큰 `/rides/active`·Ride 조회 | 200, 상태 그대로 |
| 평가 첫 제출 / 다른 내용 / 같은 내용 | 201 / 409 / 200 |
| 같은 Idempotency-Key로 Ride 생성 재전송 | 200 (같은 Ride) |
| 다른 설치로 Ride 조회 | 404 |
| anon·authenticated 스키마 권한, 표 RLS | 권한 없음, 12개 모두 RLS 켜짐 |

### 사람이 따라 할 순서 (별도 시험 DB가 있을 때)

비밀번호는 명령 인자·저장소에 넣지 말고 `PGPASSWORD` 환경변수나 `~/.pgpass`로 줍니다. **운영 DB 이름을 넣지 않았는지 두 번 확인합니다.**

```bash
pg_dump  -h <시험DB주소> -U <사용자> -d <시험DB> -Fc --schema=jinjubus -f jinjubus-<날짜>.dump
createdb -h <시험DB주소> -U <사용자> jinjubus_restore
pg_restore -h <시험DB주소> -U <사용자> -d jinjubus_restore --exit-on-error jinjubus-<날짜>.dump
# 복구 DB로 서버를 켜서 확인: health 200, 로그에 "No migration necessary"
SPRING_DATASOURCE_URL=jdbc:postgresql://<시험DB주소>:5432/jinjubus_restore ./gradlew bootRun
```

## 4. migration 순서와 되돌리는 법

- 순서: 서버가 시작할 때 Flyway가 `V1` → `V2`를 적용하고 매번 `afterMigrate.sql`(권한 회수·RLS)을 다시 실행합니다. 이미 적용된 DB에서는 아무것도 바꾸지 않습니다(`MigrationRunTests`).
- **V1만 있는 DB에 데이터를 넣고 V2를 올리는 경우를 실행했습니다(10/27):** `--spring.flyway.target=1`로 V1까지만 만든 뒤 흐름 2건 → 평소대로 서버 재시작 → `Migrating schema "jinjubus" to version "2"` 1건 적용, 다른 표 내용 해시 변화 없음, 새 열 `attempt_count` 기본 0·NOT NULL, `last_attempt_at` NULL 허용.
- 서버 코드는 V2 열을 쓰므로 **jar와 DB migration 버전을 함께 맞춥니다.** 새 jar를 오래된 DB에 붙이면 시작할 때 자동으로 V2가 올라갑니다.
- 되돌리기: Flyway undo는 쓰지 않습니다(무료판 미지원). 순서는 ① 서버 중지 ② 위 §3 방법으로 받아 둔 직전 dump를 새 DB에 `pg_restore` ③ 이전 commit의 jar로 서버 시작. 데이터를 살린 채 고쳐야 하면 V3를 새로 만드는 forward-fix로 합니다(합의 없는 DB 변경 금지, 현재 V3 계획 없음).
- 코드만 되돌릴 때는 해당 병합 commit을 `git revert -m 1 <merge>`로 되돌린 PR을 만듭니다. 이 PR은 테스트·문서만이라 되돌려도 서버 동작은 바뀌지 않습니다.

## 5. DB 연결 끊김·중복 요청 회귀 (10/27)

| 상황 | 실제 결과 | 판정 |
| --- | --- | --- |
| 시험 DB 컨테이너 정지(약 2분) | `/health` 바로 503 `DOWN`. API는 약 30초 기다린 뒤 500(Spring 기본 오류 본문, 내부 정보·토큰 노출 없음). 끊긴 동안 보낸 하차 요청은 DB에 반영되지 않음 | 데이터 손상 없음 |
| DB 다시 시작 | 첫 health 200까지 약 9초, 이후 정상. 탑승 중 Ride `RIDING` 유지, 하차 200·재전송 200, 새 흐름 정상 | 회복 |
| 서버의 DB 연결을 DB 쪽에서 모두 끊음(`pg_terminate_backend`) | 끊긴 연결을 처음 꺼낸 요청 2건이 500, 이후 정상. 실패 요청은 반영 안 됨, 같은 하차·평가 재전송 200, 평가 1건만 저장 | 회복 (`BackupRestoreTests`) |
| 같은 키 Ride 생성·같은 평가 4건 동시 | 각각 1건만 저장 | 기존 `LoadChecksTests` 통과 |

**알려진 한계(P1, 이번에 고치지 않음):** DB가 멈추면 API가 최대 30초(HikariCP 기본 대기) 뒤 500을 주고, 본문이 계약의 `{code, message}`가 아닌 Spring 기본 형식입니다. 계약에 500 오류 코드가 없어 바꾸면 API 변경이므로 하지 않았습니다. 앱(`mobile/src/serverClient.ts`)은 이 경우 "서버 요청 실패 (500 · …)"로 보여주고 입력을 유지합니다. DB 재연결 직후 요청 몇 건(측정 2건)이 500일 수 있으며 사용자가 다시 누르면 됩니다.

## 6. 이번 PR 검사 결과

- 2026-10-27 Claude Code AI, macOS·OrbStack Docker, 이 PR 작업 Branch(main `5fac0e1` + 테스트·문서): `./gradlew test --rerun` → **245개 통과, 실패 0** (기존 243 + `BackupRestoreTests` 2).
- `git diff --check` 통과, `backend/src/main`·`contracts/` 변경 없음.

## 7. 미실행·남은 일

- 실제 Supabase 운영 DB 적용·백업: 미실행(운영 DB 없음).
- Windows에서 `BackupRestoreTests` 실행: 미실행(Platform 재검증 때 확인).
- LIVE 실차·원격 푸시·실기기 수신: 미실행(MIN-57·59 한계 그대로).
- RC 판정은 Platform MIN-68이 합니다. Platform 재검증 전에는 전체 통합 완료로 기록하지 않습니다.

## 8. 데모 시연 서버 고정 (2026-11-04)

2026-10-31 결정([MIN-75](https://linear.app/minsdevs/issue/MIN-75))에 따라 실차 없이 DEMO 데이터로 시연 영상을 찍습니다. 시연에 쓸 서버 실행 방법·DEMO 데이터·설정·버전을 아래 값으로 고정해 Platform([MIN-68](https://linear.app/minsdevs/issue/MIN-68))에 넘깁니다. 민석(backend) 요청으로 Claude Code AI가 실행·작성했습니다.

### 고정 값

| 항목 | 값 |
| --- | --- |
| 코드 기준 | main `0d651ad`. 10/27 RC(§1) 이후 `backend/src/main`·`backend/src/test/resources`·`contracts/`·`build.gradle.kts` 변경 없음 |
| 실행 방법 | `cd backend && ./gradlew bootTestRun` (Windows `gradlew.bat bootTestRun`). `demo` 프로필, Docker로 빈 PostgreSQL(`postgres:17-alpine`)을 띄우고 migration V1·V2 + DEMO seed 적용, 포트 8080 |
| API·migration·jar | §1과 같음. OpenAPI sha256 `28ea3159…`, V1·V2·afterMigrate sha256 동일, `bootJar` sha256 `c6e7bd4e…` 다시 빌드해도 동일 |
| DEMO 설정 | `src/test/resources/application-demo.properties` · sha256 `74e56564e3b5a25ebce3d3ca9b8f58d99d63bf9946798101cbd365b1d0c307d5`. `source-mode=DEMO`, `stale-after=PT2M`, 진행 확인 10초마다, 원격 푸시 발송 꺼짐(기본) |
| DEMO 노선·정류장 | `src/test/resources/db/demo/R__demo_seed.sql` · sha256 `59549142886bdce3ac805fa573c559901bf46709222ac108c18ad99218934e10` |
| DEMO 도착 | `src/test/resources/demo/arrivals.json` · sha256 `032c208cd641a0b638be27db22a775fbeb0ac320e687e28c4fd2c800590ad3a3` |
| DEMO 차량 위치 | `src/test/resources/demo/vehicles.json` · sha256 `1501a17bbd9a893dca8aa028c80c63a3f90ce19411a8b3c94f563ea878e1747b` |

DEMO 데이터는 실제 노선·정류장·차량이 아닙니다. 응답에 `sourceMode: "DEMO"`가 붙고 평가는 `DEMO_DATA`로 공개 집계에서 빠집니다. 발표·영상에는 "실차 미검증, 재생/DEMO 데이터 기반 시연"으로 적습니다.

### 시연 시나리오 (서버 쪽 기대 결과)

| 단계 | 서버 응답 |
| --- | --- |
| 정류장 검색 "시연 대학" | 같은 이름 2곳(북쪽 35.1535,128.0985 / 남쪽 반대편). 지도 표시용 좌표 포함 |
| 북쪽 "시연 대학 앞" 도착 조회 | 시연100 `DEMO-V1` 3분·2정류장 전 **CONFIRMED**, 시연200 불확실, 시연100 `DEMO-V2` 불확실. 관측 시각은 매 요청 5초 전으로 계산돼 늘 FRESH |
| 시연100 방향 0 경유 정류장 | 시연 대학 앞(1) → 시연 시장(2) → 시연 역(3) |
| `DEMO-V1`·목적지 시연 역 선택 → 탑승 확인 | 201 → 200, `RIDING`, `progress.currentSequence 1`·`remainingStops 2` |
| 탑승 후 약 10초 | 서버가 기준 2 하차 알림을 한 번 판단(로그 `Ride alert ... threshold=2`). 원격 푸시는 꺼져 있어 앱 로컬 알림으로 시연 |
| 하차 → 평가 | `COMPLETED` 200 → 평가 201, `publicEligible: false`·`excludedReason: DEMO_DATA` |

차량은 시연 대학 앞에 고정이라 남은 정류장은 2에서 줄지 않습니다. 하차는 사용자가 직접 누릅니다. 새 DB에서는 ID가 매번 같게 나왔지만(정류장 1·2, 노선 1) 화면에서 고르는 방식으로 진행합니다.

### 녹화 전 확인과 주의

1. Docker를 켜고 `./gradlew bootTestRun` → `curl http://localhost:8080/health`가 200 `UP`.
2. 휴대폰은 Mac과 같은 Wi-Fi에서 **현재 Mac LAN IP:8080**으로 연결합니다. IP는 바뀝니다(10/24 `192.168.0.25`, 11/04 이 PC `192.168.0.17`). `ipconfig getifaddr en0`로 확인하고, 휴대폰 브라우저에서 `http://<IP>:8080/health`가 열리는지 먼저 봅니다.
3. **녹화가 끝날 때까지 서버를 끄지 않습니다.** 끄면 임시 DB가 사라져 앱에 저장된 설치 토큰이 401이 됩니다(11/04 재시작 후 401 확인). 앱은 401 때문에 새 설치를 자동으로 만들지 않습니다([mobile/SERVER_SETUP.md](../../mobile/SERVER_SETUP.md#토큰재시도)). 휴대폰 토큰은 서버 주소별로 저장되므로, 재시작했다면 `SERVER_PORT=8090 ./gradlew bootTestRun`처럼 포트를 바꿔 `http://<IP>:8090`으로 새로 연결합니다(11/04 LAN health 200·설치 등록 201 확인). 앱 데이터를 지우는 방법은 Mobile 쪽에서 확인합니다.
4. 이 Mac(OrbStack)에서 Testcontainers가 `Could not find a valid Docker environment`로 실패하면 서버 문제가 아니라 Docker 연결 위치 문제입니다. 같은 터미널에서 `export DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock` 후 다시 실행합니다. Docker Desktop은 해당 없음.

### 11/04 실제 검사 (Claude Code AI, macOS·OrbStack Docker, main `0d651ad`)

| 명령·동작 | 결과 |
| --- | --- |
| `./gradlew test --rerun` | 245개 통과, 실패 0 (처음 실행은 위 4번 Docker 연결 문제로 실패, 환경변수 지정 후 통과) |
| `bootTestRun` 시작 | V1·V2·demo seed 적용, 8080 시작, health 200. LAN IP로 health 200 |
| `mobile/scripts/verify-server.ts`·`verify-ride.ts`·`verify-notifications.ts` (`TEST_API_ORIGIN=http://127.0.0.1:8080`) | 세 개 모두 종료 코드 0. 오류 400/401/404/409, 다른 설치 404, 같은 Ride 복구, 알림 토큰 204/400 |
| 위 시나리오를 curl로 직접 | 선택 201 → 탑승 200(`RIDING`, 남은 2) → 약 10초 뒤 하차 알림 판단 1회(푸시 토큰 없음으로 미발송 기록) → 하차 200 → 평가 201(`DEMO_DATA`) |
| 서버 재시작 후 이전 토큰 | 401 `UNAUTHORIZED`, 새 설치 토큰은 200 |
| `SERVER_PORT=8090 bootTestRun` | LAN health 200, 설치 등록 201 |
| sha256 비교 | 계약·migration·jar 모두 §1과 같음 |

**미실행:** 실제 휴대폰 앱 화면으로 이 서버를 녹화하는 것(Mobile MIN-58·MIN-71), Windows에서 같은 순서, LIVE·실차·원격 푸시. 서버 코드는 바꾸지 않았고 Platform이 넘긴 새 서버 결함은 11/04 기준 없습니다.
