# Backend

진주동행버스 서버입니다. 담당: 민석(backend).

**현재 상태 (MIN-57, 2026-10-20):** 서버 실행, 공개 health, PostgreSQL DB 구조(Flyway migration), 익명 설치 등록·토큰 확인, 정류장 검색·근처 정류장·노선 경유 정류장·도착 예정·차량 평가 요약/상세 읽기, 푸시 토큰 등록·삭제, 탑승 선택·확인·하차·취소·목적지 변경·복구, 평가 사유·평가 제출 API가 동작합니다. 도착 예정은 DEMO fixture와 **LIVE 진주 도착 원천**(MIN-57, 인증키 필요)으로 동작합니다. LIVE 차량은 항상 UNCERTAIN이라 평가는 공개 집계에서 빠지고, LIVE 진행 정보·하차 알림은 원천 한계(G1 FAIL_FOR_LIVE)로 만들지 않습니다. DEMO는 고정 차량 위치로 진행 정보 → 하차 알림까지 연결됩니다. 실제 진주 110/120번 정적 노선·정류장 seed(MIN-44)는 DB에 적용해 확인했습니다(아래 "실제 정적 노선 seed"). LIVE 연결 시험은 저장된 공개 응답 재생이며 실차 확인이 아닙니다. 규칙: [docs/API_CONTRACT.md](docs/API_CONTRACT.md#min-57-실제-데이터-연결-2026-10-20).

- API 계약(원본): [`contracts/openapi.yaml`](../contracts/openapi.yaml) · 읽는 법: [docs/API_CONTRACT.md](docs/API_CONTRACT.md)
- DB 구조: [docs/ERD.md](docs/ERD.md)
- 출시 후보 고정 목록·시험 DB 백업/복구·되돌리는 법(MIN-65): [docs/RC_MANIFEST.md](docs/RC_MANIFEST.md)
- 데모 시연 서버 실행·DEMO 데이터·설정 고정과 녹화 전 주의(MIN-65, 11/04): [docs/RC_MANIFEST.md §8](docs/RC_MANIFEST.md#8-데모-시연-서버-고정-2026-11-04)
- 서버 설계 설명·인수(API·ERD·상태 전이·소유권/중복 방지·가중평가·기여 PR, 실행·요청·복구 재현, 11/15 검사 기록)(MIN-69): [docs/HANDOVER.md](docs/HANDOVER.md)

## 준비물

- JDK 17 이상 (Gradle 실행용). 서버 자체는 **Java 21**로 빌드되며, PC에 21이 없으면 첫 실행 때 Gradle이 자동으로 내려받습니다.
- 별도 Gradle 설치는 필요 없습니다. 저장소의 `gradlew`를 사용합니다.
- **Docker** (Docker Desktop 등, 실행 중이어야 함). 테스트와 `bootTestRun`이 빈 PostgreSQL을 Docker로 띄웁니다.

## 실행과 확인

모든 명령은 `backend/` 폴더에서 실행합니다. Windows는 `./gradlew` 대신 `gradlew.bat`을 사용합니다.

```bash
cd backend
./gradlew test          # 자동 테스트 (Docker 필요)
./gradlew bootTestRun   # 서버 실행 + 임시 DB + 시연 데이터 (http://localhost:8080, 종료는 Ctrl+C, 종료하면 DB 내용도 사라짐)
```

실제 DB에 연결할 때는 환경변수 `SPRING_DATASOURCE_URL`·`SPRING_DATASOURCE_USERNAME`·`SPRING_DATASOURCE_PASSWORD`를 넣고 `./gradlew bootRun`을 실행합니다. 서버가 시작하면서 migration을 적용합니다. DB 비밀번호는 저장소·채팅에 남기지 않습니다.

서버를 켠 상태에서 다른 터미널로 확인합니다.

```bash
# 1) health: 200과 "status":"UP"
curl -i http://localhost:8080/health

# 2) 토큰 없이 API 호출: 401과 UNAUTHORIZED
curl -i http://localhost:8080/api/v1/rides/1

# 3) 잘못된 토큰 형식: 401과 "인증 토큰 형식이 올바르지 않습니다."
curl -i -H "Authorization: Bearer abc" http://localhost:8080/api/v1/rides/1

# 4) 설치 등록: 201과 installationId·token (token은 이번 한 번만 보임)
curl -i -X POST http://localhost:8080/api/v1/installations

# 5) 받은 token으로 호출: 401이 아니면 인증 통과 (1은 없는 Ride라 404)
curl -i -H "Authorization: Bearer <위에서 받은 token>" http://localhost:8080/api/v1/rides/1
```

조회 API(MIN-45)는 bootTestRun이 넣는 시연(DEMO) 노선·정류장으로 확인합니다. 실제 정류장이 아니며 `sourceMode: "DEMO"`로 표시됩니다. ID는 실행마다 달라질 수 있으니 검색·근처 결과의 `stopId`를 사용합니다.

```bash
T=<위에서 받은 token>
# 6) 정류장 이름 검색: 200, "시연 대학 앞" 2곳(같은 이름 반대편)
curl -G -H "Authorization: Bearer $T" --data-urlencode "query=시연 대학" http://localhost:8080/api/v1/stops
# 7) 근처 정류장: 가까운 순, distanceM(m)
curl -H "Authorization: Bearer $T" "http://localhost:8080/api/v1/stops/nearby?lat=35.1534&lng=128.09852"
# 8) 도착 예정: 확인된 차량 1·불확실 2, ETA 순, 평가 요약은 확인된 차량에만
curl -H "Authorization: Bearer $T" http://localhost:8080/api/v1/stops/<stopId>/arrivals
# 9) 노선 경유 정류장(목적지 선택): 도착 응답의 routeId와 direction.code 사용
curl -H "Authorization: Bearer $T" "http://localhost:8080/api/v1/routes/<routeId>/stops?direction=0"
# 10) 차량 평가 요약: DEMO는 공개 집계 대상이 아니라 NO_RATINGS
curl -H "Authorization: Bearer $T" "http://localhost:8080/api/v1/vehicles/<vehicleId>/rating-summary?routeId=<routeId>"
# 11) 오류: 없는 정류장 404 NOT_FOUND, 빈 검색어 400 VALIDATION_ERROR
curl -i -H "Authorization: Bearer $T" http://localhost:8080/api/v1/stops/999999/arrivals
curl -i -H "Authorization: Bearer $T" "http://localhost:8080/api/v1/stops?query=%20"
```

### 실제 정적 노선 seed (MIN-44 → MIN-45)

Data가 넘긴 [`data/seeds/min44/upsert-static.sql`](../data/seeds/min44/upsert-static.sql)은 진주 110/0·120/0의 노선 2·정류장 111·경유 항목 121개입니다. 서버가 migration을 적용한 DB에 그대로 실행하며, 여러 번 실행해도 행과 ID가 같습니다. 정적 원본에서 왔다는 뜻으로 `LIVE`로 들어가므로 서버를 `JINJUBUS_DATA_SOURCE_MODE=LIVE`로 켜야 보입니다. 실시간 도착은 `JINJU_SERVICE_KEY`(공공데이터포털 인증키, 저장소·채팅에 남기지 않음)를 넣어야 동작하며, 없으면 504입니다.

```bash
psql "<DB 연결 문자열>" -v ON_ERROR_STOP=1 -f ../data/seeds/min44/upsert-static.sql
# 같은 이름 반대편: 진주시청 2곳(서로 다른 stopId)
curl -G -H "Authorization: Bearer $T" --data-urlencode "query=진주시청" http://localhost:8080/api/v1/stops
```

자동 테스트 `StaticSeedApiTests`가 같은 SQL을 빈 PostgreSQL에 두 번 적용하고, 반대편 정류장 구분·방향별 순서·이후 정류장만 목적지로 선택되는지 확인합니다.

푸시 토큰(MIN-47)은 등록·변경·삭제가 동작합니다. 하차 알림은 진행 확인 스케줄러(MIN-57)가 판단하고, 실제 Expo 발송은 `JINJUBUS_PUSH_EXPO_ENABLED=true`일 때만 합니다(기본은 꺼져 `PUSH_DISABLED`로 기록).

```bash
# 12) 푸시 토큰 등록·변경: 204 (같은 값 재전송도 204)
curl -i -X PUT -H "Authorization: Bearer $T" -H "Content-Type: application/json" \
  -d '{"expoPushToken":"ExponentPushToken[test]","platform":"IOS"}' http://localhost:8080/api/v1/installations/me/push-token
# 13) 삭제: 204 (없어도 204)
curl -i -X DELETE -H "Authorization: Bearer $T" http://localhost:8080/api/v1/installations/me/push-token
```

탑승(MIN-49) 흐름: 도착 응답의 `boardingRouteStopId`·`vehicle.vehicleId`와 경유 정류장의 뒤 순서 `routeStopId`를 씁니다.

```bash
# 14) 선택(SELECTED): 201. 같은 Idempotency-Key로 다시 보내면 200(같은 Ride)
curl -i -X POST -H "Authorization: Bearer $T" -H "Idempotency-Key: $(uuidgen)" -H "Content-Type: application/json" \
  -d '{"boardingRouteStopId":"<탑승>","destinationRouteStopId":"<목적지>","candidateVehicleId":"<vehicleId 또는 null>"}' http://localhost:8080/api/v1/rides
# 15) 앱 재실행 복구: {"ride": {...}} 또는 {"ride": null}
curl -H "Authorization: Bearer $T" http://localhost:8080/api/v1/rides/active
# 16) 탑승 확인(RIDING), 하차(COMPLETED), 취소(CANCELLED). 같은 요청을 반복해도 결과는 같음
curl -X POST -H "Authorization: Bearer $T" -H "Content-Type: application/json" -d '{"method":"USER_CONFIRM","deviceLocation":null}' http://localhost:8080/api/v1/rides/<rideId>/board
curl -X POST -H "Authorization: Bearer $T" http://localhost:8080/api/v1/rides/<rideId>/complete
curl -X POST -H "Authorization: Bearer $T" http://localhost:8080/api/v1/rides/<rideId>/cancel
```

평가(MIN-53): 하차(COMPLETED) 뒤에만 제출합니다.

```bash
# 17) 사유 목록, 평가 제출: 201. 같은 내용 재전송 200, 다른 내용 409
curl -H "Authorization: Bearer $T" http://localhost:8080/api/v1/rating-reasons
curl -i -X POST -H "Authorization: Bearer $T" -H "Content-Type: application/json" \
  -d '{"score":2,"reasonCodes":["OTHER"],"otherText":"에어컨이 너무 셌어요"}' http://localhost:8080/api/v1/rides/<rideId>/rating
```

DEMO 진행 정보·하차 알림(MIN-57, bootTestRun): `DEMO-V1`은 시연100 방향 0의 "시연 대학 앞"(순서 1)에 고정입니다. 6~8번의 CONFIRMED 후보(DEMO-V1)를 `candidateVehicleId`로 골라 목적지를 "시연 역"(순서 3)으로 선택·탑승 확인하면, Ride의 `progress`가 `currentSequence: 1`·`remainingStops: 2`이고 약 10초 안에 기준 2 하차 알림이 한 번 처리됩니다(서버 로그 `Ride alert ... threshold=2`). 실제 이동은 없는 시연 값입니다.

공개 집계 정책은 `weighted-halflife7-min5-30d-v1`(7일 반감기·5건부터 공개·최근 30일 경계 포함)입니다. Data MIN-60 검토 결과 그대로 유지하며, `RatingSyntheticCasesTests`가 Data의 경계·제외 20사례(`../data/fixtures/min60-synthetic.json`)를 실제 DB에 넣어 공개 요약과 대조합니다. 같은 Ride의 다른 평가는 저장 단계에서 409로 거부되므로 처음 평가만 집계됩니다.

동작 규칙과 설정 키는 [docs/API_CONTRACT.md](docs/API_CONTRACT.md#min-45-조회-api-동작-규칙-2026-10-12)에 있습니다.

기대 응답 예시:

```text
GET /health          → 200 {"groups":["liveness","readiness"],"status":"UP"}
GET /api/... (토큰 X) → 401 {"code":"UNAUTHORIZED","message":"인증 토큰이 필요합니다."}
```

설치 등록은 접속 주소별 1분 10회, 도착 조회는 설치별 1분 60회를 넘으면 `429 RATE_LIMITED`(+`Retry-After`)이고, 16KB보다 큰 요청 본문은 `400 VALIDATION_ERROR`입니다(MIN-61, 초기 보호값·환경변수로 조정). 점검 결과·Freeze 기준·되돌리는 법: [docs/API_CONTRACT.md](docs/API_CONTRACT.md#min-61-보안부하-점검과-freeze-기준-2026-10-20).

거부된 요청은 서버 로그에 `Rejected API request: reason=missing|malformed|unknown`으로 남습니다. 토큰 값은 기록하지 않습니다.

포트를 바꾸려면 `SERVER_PORT=9090 ./gradlew bootRun`처럼 실행합니다. 환경변수 목록은 [.env.example](.env.example)을 참고합니다.

## 구조

| 경로 | 내용 |
| --- | --- |
| `src/main/java/.../JinjuBusApplication.java` | 서버 시작점 |
| `src/main/java/.../auth/` | 설치 토큰 인증 필터(`/api/*`, 설치 등록만 예외)와 토큰 확인 인터페이스 |
| `src/main/java/.../installation/` | 설치 등록 API, 토큰 발급·해시, DB 토큰 확인 |
| `src/main/java/.../transit/` | 정류장 검색·근처·노선 경유 정류장·도착 예정 조회, 도착 원천(`ArrivalSource`, LIVE 진주 원천 `JinjuArrivalClient`)·차량 위치 원천(`VehiclePositionSource`, DEMO만) |
| `src/main/java/.../rating/` | 차량(노선 기준) 평가 요약·상세 읽기 |
| `src/main/java/.../ride/` | 탑승(Ride) 상태 전이·소유권·멱등·GPS 보조 근거, 진행 정보·하차 알림 연결(`RideProgressService`) |
| `src/test/resources/db/demo/`, `src/test/resources/demo/` | bootTestRun 전용 시연 노선·정류장·도착 fixture (운영 migration 아님) |
| `src/main/resources/db/migration/` | DB migration(`V1__...sql`)과 권한 회수 콜백(`afterMigrate.sql`) |
| `src/test/.../contract/` | `contracts/openapi.yaml` 계약 테스트 |
| `src/main/java/.../common/ApiError.java` | 공통 오류 응답 `{code, message}` |
| `src/main/resources/application.properties` | 포트·health·DB(Flyway) 설정 |
| `docs/API_CONTRACT.md` | API 계약 안내·결정·미확정 목록 |
| `docs/ERD.md` | DB 구조와 접근 경계 |
