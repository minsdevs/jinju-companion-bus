# Backend 설명·인수 문서 · MIN-69

> **실차 미검증, 재생/DEMO 데이터 기반 시연.** 이 문서의 요청·응답·DB 예시는 모두 로컬 DEMO 데이터(`시연100`, `DEMO-V1` 등)로 실행한 결과입니다. 실제 진주 버스에 타서 확인한 결과가 아니며, DEMO 결과를 LIVE 성공으로 쓰지 않습니다.

- **최종 갱신:** 2026-11-15. 민석(backend) 요청으로 Claude Code AI가 코드·테스트·병합 PR을 읽고 로컬에서 직접 실행해 작성했습니다. 2026-10-27 초안([PR #63](https://github.com/minsdevs/jinju-companion-bus/pull/63))을 최종본으로 바꾼 것입니다.
- **기준 코드:** main `2c80d5c`(2026-11-14, PR #71 병합). 서버 코드·계약·migration은 `5fac0e1`(MIN-61 Freeze, 10/20) 이후 바뀌지 않았습니다([§10](#10-검사-기록-2026-11-15)에서 확인).
- **범위:** 새 기능·API·DB 변경 없음. 지금 main에 있는 코드와 테스트만 근거로 씁니다. 버전 고정 값과 과거 실행 기록은 [RC_MANIFEST.md](RC_MANIFEST.md)에 있습니다.

| 알고 싶은 것 | 읽을 곳 |
| --- | --- |
| 서버를 켜고 요청을 보내 보기 | [§2](#2-서버-실행과-요청-재현) |
| API가 무엇이고 어떻게 검증했나 | [§3](#3-api-openapi-계약) |
| DB 표와 제약 | [§4](#4-db-구조-erd) |
| 탑승 상태가 어떻게 바뀌나 | [§5](#5-탑승-상태-전이) |
| 남의 탑승을 못 보게, 같은 요청이 두 번 저장되지 않게 | [§6](#6-소유권과-중복-제출-방지) |
| 평가 점수 계산 | [§7](#7-가중평가-계산) |
| 민석이 한 일(PR) | [§8](#8-민석의-직접-기여-pr) |
| 서버·DB가 죽었을 때 | [§9](#9-복구-절차) |
| 11/15에 실제로 돌린 검사 | [§10](#10-검사-기록-2026-11-15) |
| 하지 않은 것·한계 | [§11](#11-검증-한계와-미실행) |
| Platform(MIN-72)에 넘길 요약 | [§12](#12-min-72에-넘길-요약) |

## 1. 한 장 요약

```text
앱(Expo) ──HTTP/JSON──▶ Spring Boot 4 서버(Java 21) ──JDBC──▶ PostgreSQL (jinjubus 스키마, Flyway V1·V2)
                              │
                              └─▶ 도착 원천: DEMO fixture(시연) 또는 진주 공공 API(LIVE, 인증키 필요)
```

- 앱은 DB에 직접 붙지 않고 계약에 있는 API(경로 17개·요청 18종)만 호출합니다.
- 로그인이 없습니다. 앱 설치마다 익명 토큰을 한 번 발급하고, DB에는 토큰의 SHA-256 해시만 저장합니다.
- 서버는 `jinjubus.data.source-mode`(기본 `DEMO`) 한 종류의 데이터만 보여주며 LIVE와 DEMO를 섞지 않습니다.

| 문서 | 내용 |
| --- | --- |
| [`contracts/openapi.yaml`](../../contracts/openapi.yaml) | API 계약 원본(OpenAPI 3.1.0, 계약 버전 `1.0.0`) |
| [API_CONTRACT.md](API_CONTRACT.md) | 계약 읽는 법, 이슈별 동작 규칙, 미확정 값 |
| [ERD.md](ERD.md) | 표와 제약의 원문 설명 |
| [RC_MANIFEST.md](RC_MANIFEST.md) | 고정 버전(sha256), 10/27·11/04 실행 기록, 되돌리는 법 |
| [../README.md](../README.md) | 실행 명령과 curl 1~17번 |

### 발표에서 말할 핵심 설계 3가지

1. **탑승·목적지는 "정류장"이 아니라 "노선의 몇 번째 정류장"을 가리킨다.** 같은 이름의 정류장이 길 양쪽에 있어도, 여러 노선·방향이 같은 정류장을 지나도 섞이지 않습니다. → [§4](#4-db-구조-erd)
2. **상태 변경은 "지금 상태가 허용될 때만" 한 번의 UPDATE로, 생성은 멱등 키로, 모든 조회는 자기 설치 것만.** 통신이 끊겨 같은 요청이 다시 와도 탑승·평가가 두 번 생기지 않고, 남의 탑승은 "없음"으로 보입니다. → [§5](#5-탑승-상태-전이), [§6](#6-소유권과-중복-제출-방지)
3. **공개 평가는 "확인된 차량을 실제로 탄 기록"만, 최근 평가에 더 큰 가중치.** 엉뚱한 차량에 평가가 붙지 않게 하고, 오래된 평가의 영향은 줄입니다. → [§7](#7-가중평가-계산)

"핵심 설계 3가지를 자기 말로 설명"은 민석 본인이 이 문서를 읽고 직접 해야 하는 항목입니다. AI가 대신 완료 처리하지 않습니다.

## 2. 서버 실행과 요청 재현

다른 팀원이 이 절만 보고 서버를 켜고 선택 → 탑승 → 하차 → 평가까지 따라 할 수 있게 적었습니다. 아래 명령과 결과는 2026-11-15에 그대로 실행해 확인한 것입니다.

### 준비물

- **Docker**가 켜져 있어야 합니다(Docker Desktop 등). 테스트와 `bootTestRun`이 빈 PostgreSQL을 Docker로 띄웁니다.
- JDK 17 이상(Gradle 실행용). 서버는 Java 21로 빌드되며 PC에 없으면 Gradle이 자동으로 내려받습니다. Gradle은 따로 설치하지 않습니다.
- Windows는 `./gradlew` 대신 `gradlew.bat`을 쓰고, curl 명령은 Git Bash에서 실행합니다.

### 서버 켜기

```bash
cd backend
./gradlew test          # 자동 테스트 245개. 마지막 줄이 BUILD SUCCESSFUL
./gradlew bootTestRun   # 서버 + 임시 DB + DEMO 데이터, http://localhost:8080 (종료는 Ctrl+C)
```

`bootTestRun`은 `demo` 프로필로 migration V1·V2와 DEMO seed를 적용합니다. **서버를 끄면 임시 DB도 사라집니다.**

### 요청 보내기 (다른 터미널)

```bash
B=http://localhost:8080
curl -i $B/health                                  # 200 {"groups":["liveness","readiness"],"status":"UP"}

# 1) 설치 등록. 토큰은 이번 한 번만 나오므로 화면에 찍지 않고 변수에 담는다
T=$(curl -s -X POST $B/api/v1/installations | sed -E 's/.*"token":"([^"]+)".*/\1/')
A="Authorization: Bearer $T"

# 2) 조회
curl -s -G -H "$A" --data-urlencode "query=시연 대학" $B/api/v1/stops   # 같은 이름 2곳(stopId 1·2)
curl -s -H "$A" $B/api/v1/stops/1/arrivals                              # 시연100 DEMO-V1이 CONFIRMED
curl -s -H "$A" "$B/api/v1/routes/1/stops?direction=0"                  # 시연 대학 앞(6) → 시연 시장(5) → 시연 역(4)

# 3) 선택 → 탑승 확인 → 하차 → 평가
RIDE=$(curl -s -X POST $B/api/v1/rides -H "$A" -H "Content-Type: application/json" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"boardingRouteStopId":"6","destinationRouteStopId":"4","candidateVehicleId":"1"}' \
  | sed -E 's/.*"rideId":"([^"]+)".*/\1/')
curl -s -X POST $B/api/v1/rides/$RIDE/board -H "$A" -H "Content-Type: application/json" \
  -d '{"method":"USER_CONFIRM","deviceLocation":null}'              # "status":"RIDING", remainingStops 2
curl -s -X POST $B/api/v1/rides/$RIDE/complete -H "$A"              # "status":"COMPLETED"
curl -s -i -X POST $B/api/v1/rides/$RIDE/rating -H "$A" -H "Content-Type: application/json" \
  -d '{"score":2,"reasonCodes":["OTHER"],"otherText":"에어컨이 너무 셌어요"}'   # 201, excludedReason DEMO_DATA

# 4) 다시 보내 보기: 같은 평가는 200, 내용을 바꾸면 409
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/v1/rides/$RIDE/rating -H "$A" \
  -H "Content-Type: application/json" -d '{"score":2,"reasonCodes":["OTHER"],"otherText":"에어컨이 너무 셌어요"}'
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/v1/rides/$RIDE/rating -H "$A" \
  -H "Content-Type: application/json" -d '{"score":5,"reasonCodes":[]}'

# 5) 다른 설치로 같은 탑승을 보면 404
T2=$(curl -s -X POST $B/api/v1/installations | sed -E 's/.*"token":"([^"]+)".*/\1/')
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $T2" $B/api/v1/rides/$RIDE
```

- ID(정류장 `1`, 노선 `1`, 탑승 위치 `6`, 목적지 `4`, 차량 `1`)는 11/15에 새 DB로 네 번 실행해 모두 이 값이었습니다. 다르게 나오면 2)의 응답에서 `boardingRouteStopId`·`routeStopId`·`vehicle.vehicleId`를 읽어 바꿉니다.
- `uuidgen`이 없으면 `Idempotency-Key`에 매번 새 UUID 값을 직접 넣습니다. 같은 값을 다시 쓰면 새 탑승이 아니라 예전 탑승이 그대로 돌아옵니다([§6](#6-소유권과-중복-제출-방지)).
- 하차 알림 판단까지 보려면 탑승 확인(`board`) 뒤 하차(`complete`) 전에 10초 이상 기다립니다. 그러면 서버 로그에 `Ride alert not sent: ride=… threshold=2 reason=NO_PUSH_TOKEN`이 한 줄 나옵니다. 남은 2정류장 하차 알림을 한 번 판단했고, 등록된 푸시 토큰이 없어 보내지 않았다는 뜻입니다. 위 명령을 한꺼번에 붙여 넣으면 바로 하차하므로 이 줄은 나오지 않습니다.
- 더 많은 요청(근처 정류장, 푸시 토큰, 취소, 목적지 변경)은 [../README.md](../README.md)의 curl 1~17번에 있습니다.

## 3. API (OpenAPI 계약)

원본은 [`contracts/openapi.yaml`](../../contracts/openapi.yaml)입니다. 앱 타입도 이 파일에서 만듭니다. 계약에는 경로 17개·요청 18종이 있고 모두 구현됐습니다.

| 화면 | 요청 | 성공 | 계약에 있는 오류 | 구현 |
| --- | --- | --- | --- | --- |
| 첫 실행 | `POST /api/v1/installations` (토큰 없이) | 201 | 429 | [`InstallationController`](../src/main/java/io/github/minsdevs/jinjubus/installation/InstallationController.java) |
| 알림 설정 | `PUT /api/v1/installations/me/push-token` | 204 | 400·401 | [`PushTokenController`](../src/main/java/io/github/minsdevs/jinjubus/installation/PushTokenController.java) |
| | `DELETE /api/v1/installations/me/push-token` | 204 | 401 | 같음 |
| 지도 홈 | `GET /api/v1/stops?query=` | 200 | 400·401 | [`TransitController`](../src/main/java/io/github/minsdevs/jinjubus/transit/TransitController.java) |
| | `GET /api/v1/stops/nearby?lat=&lng=` | 200 | 400·401 | 같음 |
| 버스 비교 | `GET /api/v1/stops/{stopId}/arrivals` | 200 | 401·404·429·504 | 같음 |
| 목적지 선택 | `GET /api/v1/routes/{routeId}/stops?direction=` | 200 | 400·401·404 | 같음 |
| 차량 평가 보기 | `GET /api/v1/vehicles/{vehicleId}/rating-summary?routeId=` | 200 | 400·401·404 | [`VehicleRatingController`](../src/main/java/io/github/minsdevs/jinjubus/rating/VehicleRatingController.java) |
| | `GET /api/v1/vehicles/{vehicleId}/ratings?routeId=` | 200 | 400·401·404 | 같음 |
| 탑승 선택 | `POST /api/v1/rides` (`Idempotency-Key` 필수) | 201, 재전송 200 | 400·401·404·409 | [`RideController`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideController.java) |
| 앱 재실행 복구 | `GET /api/v1/rides/active` | 200 | 401 | 같음 |
| 탑승 중 | `GET /api/v1/rides/{rideId}` | 200 | 401·404 | 같음 |
| | `POST /api/v1/rides/{rideId}/board` | 200 | 400·401·404·409 | 같음 |
| | `POST /api/v1/rides/{rideId}/complete` | 200 | 401·404·409 | 같음 |
| | `POST /api/v1/rides/{rideId}/cancel` | 200 | 401·404·409 | 같음 |
| | `PATCH /api/v1/rides/{rideId}/destination` | 200 | 400·401·404·409 | 같음 |
| 평가 | `GET /api/v1/rating-reasons` | 200 | 401 | [`RatingController`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingController.java) |
| | `POST /api/v1/rides/{rideId}/rating` | 201, 재전송 200 | 400·401·404·409 | 같음 |

계약 밖의 공개 주소는 `GET /health` 하나입니다(200 `UP`, DB가 끊기면 503 `DOWN`).

### 공통 규칙

- 설치 등록을 뺀 모든 `/api` 요청은 `Authorization: Bearer <설치 토큰>`이 필요합니다. 토큰은 43자 `[A-Za-z0-9_-]`이고, 없거나·형식이 틀리거나·등록되지 않았으면 401입니다([`InstallationTokenFilter`](../src/main/java/io/github/minsdevs/jinjubus/auth/InstallationTokenFilter.java#L55-L75)). 쿼리 문자열로 보낸 토큰은 받지 않습니다.
- 오류 본문은 항상 `{ "code", "message", "fieldErrors"? }`이고 앱은 `code`로 분기합니다. 코드 표는 [API_CONTRACT.md §3](API_CONTRACT.md#3-오류와-일부-기능-축소-구분)에 있습니다.
- `STALE_DATA`·`VEHICLE_UNCERTAIN`은 오류가 아니라 200 응답의 `meta.notices`에 들어갑니다. 화면은 유지하고 안내만 보여주라는 뜻입니다.
- ID는 서버 DB의 불투명 문자열입니다. 형식이 맞지 않는 ID도 404입니다.

### 실제 예시 (11/15 로컬 DEMO)

```text
GET /api/v1/stops/1/arrivals → 200
{"stop":{"stopId":"1","name":"시연 대학 앞",...},
 "meta":{"sourceMode":"DEMO","freshnessState":"FRESH","notices":["VEHICLE_UNCERTAIN"],...},
 "arrivals":[
  {"routeNo":"시연100","boardingRouteStopId":"6","etaSeconds":180,"remainingStops":2,
   "vehicle":{"vehicleId":"1","vehicleNo":"DEMO-V1"},"vehicleMatch":"CONFIRMED",
   "ratingSummary":{"displayState":"NO_RATINGS","publicCount":0,"score":null,"minimumCount":5,"windowDays":30}},
  {"routeNo":"시연100","etaSeconds":900,"vehicle":{"vehicleId":"2","vehicleNo":"DEMO-V2"},"vehicleMatch":"UNCERTAIN","ratingSummary":null},
  {"routeNo":"시연200","etaSeconds":420,"vehicle":null,"vehicleMatch":"UNCERTAIN","ratingSummary":null}]}

GET /api/v1/rides/active (토큰 없음)   → 401 {"code":"UNAUTHORIZED","message":"인증 토큰이 필요합니다."}
GET /api/v1/stops/999999/arrivals      → 404 {"code":"NOT_FOUND","message":"요청한 정보를 찾을 수 없습니다."}
GET /api/v1/stops?query=%20            → 400 {"code":"VALIDATION_ERROR","message":"입력 값을 확인해 주세요.",
                                              "fieldErrors":[{"field":"query","reason":"앞뒤 공백을 뺀 1~30자로 입력해 주세요."}]}
POST /api/v1/rides (17KB 본문)         → 400 fieldErrors [{"field":"body","reason":"요청 본문이 너무 큽니다."}]
```

평가 요약은 확인된 차량(`CONFIRMED`)에만 붙습니다. DEMO 평가는 공개 집계에서 빠지므로 **시연에서는 평가를 여러 번 제출해도 요약이 계속 `NO_RATINGS`입니다.** 고장이 아니라 설계입니다([§7](#7-가중평가-계산)).

### 왜 계약 파일을 먼저 두었나

앱(희원)과 서버(민석)를 따로 만들기 때문에, 말로 맞추면 필드 이름·null 처리에서 어긋납니다. 계약 파일 하나를 원본으로 두고 서버 테스트가 그 파일과 대조하게 했습니다.

- [`OpenApiContractTests`](../src/test/java/io/github/minsdevs/jinjubus/contract/OpenApiContractTests.java) 7개: 참조가 모두 풀리는지, 모든 요청에 고유 ID와 인증 오류가 선언됐는지, **계약의 모든 예시가 스키마와 맞는지**.
- [`ImplementedEndpointsContractTests`](../src/test/java/io/github/minsdevs/jinjubus/contract/ImplementedEndpointsContractTests.java)와 API 테스트(`TransitApiTests`·`RideApiTests`·`RatingApiTests`·`PushTokenApiTests`·`LiveSourceApiTests` 등)가 **실제 서버 응답을 계약 스키마로 검사**합니다.
- 계약 파일 sha256은 [RC_MANIFEST.md §1](RC_MANIFEST.md#1-고정-버전)에 고정돼 있고 11/15에도 같았습니다.

**한계:** 응답 형식이 계약과 같다는 것이지, 값이 실제 버스와 맞다는 뜻이 아닙니다. LIVE 도착은 저장된 공개 응답을 재생해 시험했습니다(실차 아님).

## 4. DB 구조 (ERD)

실제 정의는 [`V1__initial_schema.sql`](../src/main/resources/db/migration/V1__initial_schema.sql)과 [`V2__notification_retry.sql`](../src/main/resources/db/migration/V2__notification_retry.sql)이 원본입니다. 표는 11개이고(Flyway 기록 표까지 12개) 모두 `jinjubus` 스키마에 있습니다.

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

| 묶음 | 표 | 한 줄 설명 |
| --- | --- | --- |
| 누구 | `installation`, `push_device` | 익명 설치(토큰 해시만), 설치당 푸시 토큰 1개 |
| 어디 | `route`, `stop`, `route_stop`, `vehicle` | 노선·정류장·**노선의 정류장 통과 순서**·차량. `source_mode`로 LIVE/DEMO 구분 |
| 탑승 | `ride` | 한 번의 탑승. 상태·확인 방법/결과·GPS 근거 |
| 평가 | `rating`, `rating_reason`, `rating_reason_selection` | 탑승당 평가 1건, 사유 코드(지금은 `OTHER`만) |
| 알림 | `notification_delivery` | 탑승·기준(2, 1)마다 한 번의 하차 알림 기록 |

### `route_stop`이 핵심인 이유 (실제 DEMO 행)

```text
route_stop.id | 노선    | 방향 | 순서 | stop.id | 정류장 이름
            6 | 시연100 | 0    | 1    | 1       | 시연 대학 앞   ← 북쪽
            5 | 시연100 | 0    | 2    | 3       | 시연 시장
            4 | 시연100 | 0    | 3    | 4       | 시연 역
            3 | 시연100 | 1    | 1    | 4       | 시연 역
            2 | 시연100 | 1    | 2    | 3       | 시연 시장
            1 | 시연100 | 1    | 3    | 2       | 시연 대학 앞   ← 남쪽(같은 이름, 반대편)
            8 | 시연200 | 0    | 1    | 1       | 시연 대학 앞
            7 | 시연200 | 0    | 2    | 4       | 시연 역
```

"시연 역"은 정류장으로는 하나(`stop.id` 4)지만 `route_stop`으로는 세 행(4·3·7)입니다. 탑승이 `stop`을 가리키면 "시연100 방향 0으로 가는 중"인지 "방향 1의 출발점"인지 알 수 없습니다. 그래서 `ride.boarding_route_stop_id`·`destination_route_stop_id`는 `route_stop`을 가리키고, 외래키가 (route_stop, route, direction) 세 값을 함께 묶습니다([V1 L42-L51](../src/main/resources/db/migration/V1__initial_schema.sql#L42-L51), [L93-L96](../src/main/resources/db/migration/V1__initial_schema.sql#L93-L96)).

실제 진주 데이터에서도 같은 일이 있습니다. Data MIN-44 seed(진주 110·120번)는 정류장 111곳·방문 항목 121개로, 두 노선이 함께 지나는 정류장이 있고 "진주시청"처럼 같은 이름의 정류장이 서로 다른 ID로 2곳 있습니다([docs/data/MIN-44.md](../../docs/data/MIN-44.md)). 한 노선·방향 안에서 같은 정류장을 다시 지나는 경우는 이 seed의 실제 원본에는 없어서(0건), 합성 자료와 `SchemaMigrationTests.sameStopTwiceOnRouteIsAllowedButSequenceIsUnique`로만 확인했습니다.

### DB가 직접 막는 것 (11/15 시험 DB에서 실행, 모두 ROLLBACK)

| 넣어 본 것 | DB 오류 |
| --- | --- |
| 시연200의 정류장 행(8)을 시연100 탑승의 탑승 위치로 | `violates foreign key constraint "ride_boarding_route_stop_id_route_id_direction_fkey"` · `Key (…)=(8, 1, 0) is not present in table "route_stop"` |
| 방향 1의 행(1)을 방향 0 탑승의 목적지로 | `violates foreign key constraint "ride_destination_route_stop_id_route_id_direction_fkey"` |
| 같은 설치에 진행 중 탑승 2개 | `duplicate key value violates unique constraint "ride_one_active_per_installation"` |
| 같은 탑승에 평가 한 번 더 | `duplicate key value violates unique constraint "rating_ride_id_key"` |
| 탑승 시각 없는 `COMPLETED` | `violates check constraint "ride_check4"` |
| 제외 이유가 있는데 `public_eligible = true` | `violates check constraint "rating_check"` |

"목적지가 탑승보다 뒤 순서"는 순서 비교가 필요해 DB가 아니라 서버 코드가 검사합니다([`RideService.checkDestination`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideService.java#L190-L198)).

### 개인정보·접근 경계

- 토큰 원문 열이 없습니다. `installation`의 열은 `id, token_hash, created_at, revoked_at`뿐이고 해시는 32바이트입니다([`InstallationTokens`](../src/main/java/io/github/minsdevs/jinjubus/installation/InstallationTokens.java)).
- 좌표·이동 경로 열이 없습니다. 위치를 보내 탑승 확인을 해도 `ride`에는 `gps_evidence`와 정수 m 거리·정확도만 남습니다(11/15: `INCONCLUSIVE | 11 | 12`).
- [`afterMigrate.sql`](../src/main/resources/db/migration/afterMigrate.sql)이 migrate 때마다 `anon`·`authenticated` 권한을 회수하고 모든 표에 RLS를 켭니다(11/15: 12개 표 모두 RLS, 두 역할 권한 없음).

**한계:** 실제 Supabase 프로젝트에는 적용하지 않았습니다. 시험은 Supabase와 비슷한 역할을 만든 로컬 PostgreSQL 17입니다. 원천 필드 형식이 미확정인 열은 [ERD.md](ERD.md#원천-데이터-미확정-min-373944-결과에-따라-v2에서-조정)에 있습니다.

## 5. 탑승 상태 전이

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

| 요청 | SELECTED | RIDING | COMPLETED | CANCELLED | EXPIRED |
| --- | --- | --- | --- | --- | --- |
| `board` | → RIDING | 그대로 200 | 409 | 409 | 409 |
| `complete` | 409 (탑승 전) | → COMPLETED | 그대로 200 | 409 | 409 |
| `cancel` | → CANCELLED | → CANCELLED | 409 | 그대로 200 | 409 |
| `destination` | 변경 | 변경 | 409 | 409 | 409 |

표의 원본은 [`RideService`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideService.java#L27-L48) 주석이고 테스트는 [`RideApiTests`](../src/test/java/io/github/minsdevs/jinjubus/ride/RideApiTests.java)입니다.

### 어떻게 구현했나

상태를 바꾸는 SQL마다 "지금 상태가 허용될 때만"이라는 조건이 붙어 있습니다([`RideRepository`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideRepository.java#L130-L155)).

```sql
UPDATE jinjubus.ride SET status = 'COMPLETED', ended_at = :now, updated_at = :now
WHERE id = :ride AND installation_id = :installation AND status = 'RIDING'
```

바뀐 행이 1개면 성공입니다. 0개면 다시 읽어서 이미 목표 상태면 같은 결과를 200으로 돌려주고, 아니면 409입니다([`RideService.transitionLost`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideService.java#L234-L241)). 상태와 시각이 어긋난 행은 DB CHECK가 거부합니다([V1 L102-L108](../src/main/resources/db/migration/V1__initial_schema.sql#L102-L108)).

### 실제 순서 (11/15 로컬 DEMO)

| 요청 | 응답 |
| --- | --- |
| 선택 | 201 `SELECTED`, `vehicle` DEMO-V1, `progress` null |
| 탑승 전 하차 | 409 `탑승 확인 전에는 하차할 수 없습니다. 잘못 고른 버스면 취소해 주세요.` |
| 탑승 전 평가 | 409 `하차를 마친 탑승만 평가할 수 있습니다.` |
| 탑승 확인 | 200 `RIDING`, `verification.result` CONFIRMED, `progress` `currentSequence 1`·`remainingStops 2` |
| 탑승 확인 재전송 | 200, `boardedAt` 그대로 |
| `method: "NFC"` | 400 `NFC 확인은 아직 지원하지 않습니다(P1). USER_CONFIRM으로 보내 주세요.` |
| 하차 / 하차 재전송 | 200 / 200, `endedAt` 같은 값 |
| 끝난 뒤 취소 / 목적지 변경 | 409 / 409 |
| (두 번째 탑승) 선택 → 목적지 변경 → 취소 → 취소 재전송 | 201 → 200 → 200 `CANCELLED` → 200 |
| 취소된 탑승 평가 | 409 |

### 왜 이렇게 했나

- 버스 안에서는 통신이 자주 끊겨 앱이 같은 요청을 다시 보냅니다. "이미 그 상태면 성공"으로 답해야 앱이 재시도해도 안전합니다.
- 잠금 없이 DB 한 문장으로 처리해 동시에 온 요청도 한 번만 적용됩니다(`RideApiTests.concurrentCompleteIsAppliedOnce`: 동시 하차에 `endedAt` 하나).
- **서버는 탑승을 자동으로 끝내지 않습니다.** 목적지를 지났거나 차량 정보가 사라져도 끝내는 것은 사용자입니다. 서버가 추측으로 끝내면 엉뚱한 탑승에 평가가 붙습니다(`RideApiTests.ridingIsNeverExpiredOrAutoCompleted`).

### 진행 정보와 하차 알림

`progress`(남은 정류장 수)는 RIDING이고 차량이 정해진 탑승만 계산합니다([`RideProgressService`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideProgressService.java)). 남은 2정류장·1정류장에서 각각 한 번 알림을 판단하고 (탑승, 기준) UNIQUE로 중복을 막습니다.

**한계:** 지금은 DEMO에서만 값이 있습니다. DEMO 차량은 "시연 대학 앞"에 고정이라 남은 정류장은 2에서 줄지 않습니다. LIVE는 차량을 확정할 수 없어(Data G1 FAIL_FOR_LIVE, [docs/data/MIN-43.md](../../docs/data/MIN-43.md)) `progress`가 null이고 알림도 나가지 않습니다. 선택 만료 시간과 GPS 판정 기준은 근거가 없어 비워 두었습니다.

## 6. 소유권과 중복 제출 방지

막는 장치는 겹겹이 있습니다. 앞 단계가 뚫려도 뒤 단계(DB 제약)가 막습니다.

| 막으려는 것 | 장치 | 코드 | 11/15 실제 응답 |
| --- | --- | --- | --- |
| 남의 탑승 조회·하차·평가 | 모든 조회·변경 SQL에 `installation_id = :installation`. 없으면 404(있는지도 알려주지 않음) | [`RideRepository.findOwned`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideRepository.java#L87-L92), [`RatingWriteRepository.findRide`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingWriteRepository.java#L32-L41) | 다른 설치의 조회·하차·평가 모두 404, 그 설치의 `active`는 `{"ride":null}` |
| 재전송으로 탑승이 두 개 | (설치, `Idempotency-Key`) UNIQUE + 본문 SHA-256 비교 | [`RideService.create`·`replay`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideService.java#L77-L105), [V1 L92](../src/main/resources/db/migration/V1__initial_schema.sql#L92) | 같은 키·같은 본문 200(같은 `rideId`), 같은 키·다른 본문 409 `같은 요청 키로 다른 내용을 보냈습니다.` |
| 한 사람이 탑승 여러 개 | 설치당 진행 중(SELECTED·RIDING) 1개, 부분 UNIQUE 인덱스 | [V1 L112-L113](../src/main/resources/db/migration/V1__initial_schema.sql#L112-L113) | 새 키로 선택 409 `진행 중인 탑승이 있습니다.` |
| 하차가 두 번 적용 | 조건부 UPDATE([§5](#5-탑승-상태-전이)) | [`RideRepository.complete`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideRepository.java#L143-L148) | 하차 재전송 200, `endedAt` 같은 값 |
| 평가 중복·바꿔치기 | `rating.ride_id` UNIQUE + `ON CONFLICT DO NOTHING`, 이미 있으면 내용 비교 | [`RatingWriteRepository.insert`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingWriteRepository.java#L43-L54), [`RatingWriteService.submit`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingWriteService.java#L56-L78) | 첫 제출 201, 같은 내용 200, 다른 내용 409 `이미 다른 내용으로 평가했습니다.` DB의 `rating` 1행 |
| 임의 차량으로 평가 대상 바꾸기 | 앱이 보낸 차량은 서버가 원천 도착에서 같은 노선·방향·탑승 위치의 CONFIRMED 후보로 다시 확인될 때만 저장 | [`RideService.verifiedCandidate`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideService.java#L200-L221) | UNCERTAIN 후보(`vehicleId` 2)를 보내면 201이지만 `vehicle: null` |
| 같은 알림 두 번 | (탑승, 기준) UNIQUE + `ON CONFLICT DO NOTHING` | [`AlertRepository`](../src/main/java/io/github/minsdevs/jinjubus/alert/AlertRepository.java#L35-L48) | 알림 판단 로그 1줄, `notification_delivery` 1행 |

### 멱등 키를 쉽게 말하면

앱이 "선택" 요청마다 새 UUID를 만들어 `Idempotency-Key` 헤더에 넣습니다. 응답을 못 받아 다시 보낼 때는 **같은 UUID**를 씁니다. 서버는 (설치, 키)가 이미 있으면 새로 만들지 않고 처음 만든 탑승을 200으로 돌려줍니다. 탑승이 이미 끝났어도 같습니다(11/15: 하차 뒤 같은 키 재전송 → 200 `COMPLETED`). 같은 키로 다른 내용을 보내면 실수이므로 409입니다.

### 근거 테스트

- 소유권: `SecurityChecksTests.otherInstallationCannotReadChangeOrRateRide`, `RideApiTests.otherInstallationCannotSeeOrChangeRide`, `RatingApiTests.onlyOwnCompletedRideCanBeRated`
- 중복: `RideApiTests.sameKeySameBodyReplaysAndDifferentBodyConflicts`·`concurrentCreateWithSameKeyMakesOneRide`·`concurrentCreateWithDifferentKeysKeepsOneActiveRide`, `RatingApiTests.concurrentSameRatingIsStoredOnce`·`concurrentDifferentRatingsKeepOnlyFirst`, `LoadChecksTests.duplicateSubmissionsAtOnceStoreOneRideAndOneRating`
- DB 제약: `SchemaMigrationTests.onlyOneActiveRidePerInstallation`·`ratingIsOncePerRide`·`stopAlertIsOncePerThreshold`
- DB 연결이 끊긴 뒤 재전송: `BackupRestoreTests.droppedDatabaseConnectionsRecoverWithoutDuplicates`

### 한계

- 익명 토큰이 곧 신원입니다. 토큰을 잃으면(재설치) 이전 탑승·평가와 이어지지 않고, 한 사람이 앱을 다시 설치해 새 설치로 평가하는 것은 막지 못합니다.
- 호출 제한(설치 등록 접속 주소별 1분 10회, 도착 조회 설치별 1분 60회)은 서버 메모리의 초기 보호값입니다. 재시작하면 초기화되고 서버를 여러 대로 늘리면 그만큼 느슨해집니다.
- 동시성 시험은 한 PC에서 4~8개 요청을 동시에 보낸 것입니다. 실제 사용자 규모의 부하는 시험하지 않았습니다.

## 7. 가중평가 계산

### 무엇을 세나

공개 점수에 들어가는 평가는 아래를 모두 만족해야 합니다([`RatingReadRepository`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingReadRepository.java#L16-L23), [`RideViews.publicEligible`](../src/main/java/io/github/minsdevs/jinjubus/ride/RideViews.java#L45-L51)).

- LIVE 데이터이고(`source_mode = 'LIVE'`), 하차를 마쳤고(`COMPLETED`), 차량이 `CONFIRMED`로 확인된 탑승의 평가
- 저장할 때 `public_eligible = true`였던 평가
- 최근 30일 안(경계 포함)

조건에 안 맞는 평가도 **저장은 합니다.** 이유만 남기고 집계에서 뺍니다: DEMO → `DEMO_DATA`, 차량 미확인 → `VEHICLE_NOT_CONFIRMED`. 집계 단위는 (노선, 차량)입니다.

### 계산식

[`RatingReadService.weightedScore`](../src/main/java/io/github/minsdevs/jinjubus/rating/RatingReadService.java#L66-L77):

```text
가중치 w = 2^(−경과일 / 7)          ← 7일마다 절반(반감기 7일)
점수   = Σ(별점 × w) / Σw           ← 소수 첫째 자리 반올림(HALF_UP)
```

| 공개 대상 평가 수 | `displayState` | 점수 |
| --- | --- | --- |
| 0건 | `NO_RATINGS` | 없음 |
| 1~4건 | `INSUFFICIENT` | 없음(사유 건수도 비움) |
| 5건 이상 | `PUBLISHED` | 위 식 |

정책 이름은 `weighted-halflife7-min5-30d-v1`입니다. 반감기나 기준을 바꾸면 이름도 올립니다([`application.properties`](../src/main/resources/application.properties#L34-L36)).

### 손계산 예시

5점(오늘)·5점(3일 전)·4점(7일 전)·2점(14일 전)·3점(21일 전)인 경우:

| 별점 | 경과일 | w = 2^(−일/7) | 별점 × w |
| --- | --- | --- | --- |
| 5 | 0 | 1.000 | 5.000 |
| 5 | 3 | 0.743 | 3.715 |
| 4 | 7 | 0.500 | 2.000 |
| 2 | 14 | 0.250 | 0.500 |
| 3 | 21 | 0.125 | 0.375 |
| 합 | | 2.618 | 11.590 |

점수 = 11.590 / 2.618 = 4.427 → **4.4**. 단순 평균이면 (5+5+4+2+3)/5 = 3.8입니다. 오래된 낮은 점수보다 최근 평가가 더 반영됩니다.

테스트가 고정해 둔 사례([`weighted-score-cases.json`](../src/test/resources/rating/weighted-score-cases.json), `RatingPolicyCasesTest`):

| 사례 | 계산 | 기대 점수 |
| --- | --- | --- |
| 오늘 5점 4건 + 7일 전 1점 | (20 + 1×0.5) / 4.5 = 4.556 | 4.6 |
| 오늘 1점 4건 + 14일 전 5점 | (4 + 5×0.25) / 4.25 = 1.235 | 1.2 |
| 오늘 4·4·4·5 | 4.25 | 4.3 (HALF_UP) |

### 왜 이렇게 했나

- **확인된 차량만:** 이 앱의 핵심 가치는 다음 사람이 차량을 고르는 근거입니다. 엉뚱한 차량에 평가가 붙으면 그 근거가 무너집니다.
- **5건부터:** 한두 명의 평가로 차량 점수가 정해지지 않게 합니다.
- **최근에 가중치:** 기사나 차량 상태는 바뀝니다. 한 달 전 평가가 어제 평가와 같은 무게면 지금 상태를 못 보여줍니다.
- **5점은 사유 없음, 1~4점은 사유 1개 이상:** 낮은 점수에는 이유를 남기게 합니다. 기타 글은 비공개로 저장하고 응답에는 `hasOtherText`만 줍니다.

### 근거 테스트

`RatingApiTests.fourRatingsHaveNoScoreAndFifthPublishes`·`thirtyDayWindowIncludesBoundaryAndExcludesAfter`·`demoAndUnconfirmedVehicleAreStoredButNotPublic`, `RatingPolicyCasesTest`(손계산 6사례), `RatingSyntheticCasesTests`(Data MIN-60의 경계·제외 20사례 [`min60-synthetic.json`](../../data/fixtures/min60-synthetic.json)를 실제 DB에 넣어 공개 요약과 대조).

### 한계

- **지금은 공개되는 평가가 없습니다.** LIVE는 차량을 확정할 수 없어 `publicEligible`이 항상 false이고, DEMO는 `DEMO_DATA`로 빠집니다. 공개 점수 계산은 테스트가 DB에 직접 넣은 가상 평가로만 확인했습니다.
- 7일 반감기·5건·30일은 검증된 최적값이 아닌 초기 정책입니다. Data MIN-60은 계산이 식대로 나오는지만 확인했습니다([docs/data/MIN-60.md](../../docs/data/MIN-60.md)). 실제 이용자 평가로 조정한 적이 없습니다.
- 사유 코드는 `OTHER`(기타) 하나뿐입니다.

## 8. 민석의 직접 기여 PR

민석 계정(GitHub `minsdevs`)으로 올려 main에 병합한 backend PR은 15건입니다. `backend/`·`contracts/`를 바꾼 commit의 작성자는 모두 민석 계정입니다(11/15 `git log` 확인). 코드는 민석의 요청으로 AI(Claude Code)가 작성·실행했고, 각 PR 본문에 실제로 실행한 검사와 미확인 항목이 적혀 있습니다.

| PR | 병합일 · commit | 이슈 | 내용 | 규모 |
| --- | --- | --- | --- | --- |
| [#5](https://github.com/minsdevs/jinju-companion-bus/pull/5) | 10/06 · `44be35a` | MIN-36 | 서버 실행·health·앱 연결 규칙 | +855, 21파일 |
| [#6](https://github.com/minsdevs/jinju-companion-bus/pull/6) | 10/07 · `3d00ae6` | MIN-40 | DB 구조(V1)·설치 토큰·API 계약 v1 초안 | +2565/−94, 25파일 |
| [#12](https://github.com/minsdevs/jinju-companion-bus/pull/12) | 10/10 · `836339b` | MIN-40 | API 계약 v1 확정, 모바일 호환 수정 | +225/−132, 15파일 ※ |
| [#19](https://github.com/minsdevs/jinju-companion-bus/pull/19) | 10/12 · `e33ef59` | MIN-45 | 정류장·노선·도착·평가 요약 조회 API | +1978/−14, 33파일 |
| [#20](https://github.com/minsdevs/jinju-companion-bus/pull/20) | 10/12 · `68e9b05` | MIN-47 | 푸시 토큰 등록·변경·삭제, 알림 이벤트 계약 | +374/−5, 7파일 |
| [#21](https://github.com/minsdevs/jinju-companion-bus/pull/21) | 10/12 · `44745ad` | MIN-49 | 탑승 선택·확인·하차·취소·복구(상태 전이·소유권·멱등) | +1531/−11, 17파일 |
| [#22](https://github.com/minsdevs/jinju-companion-bus/pull/22) | 10/12 · `36b24c9` | MIN-47 | 하차 알림 발송·중복 방지·재시도(V2) | +934/−10, 15파일 |
| [#23](https://github.com/minsdevs/jinju-companion-bus/pull/23) | 10/12 · `3f56ef7` | MIN-53 | 평가 저장·중복 제출 방지·공개 자격 | +988/−10, 11파일 |
| [#28](https://github.com/minsdevs/jinju-companion-bus/pull/28) | 10/14 · `b0547b3` | MIN-45 | Data MIN-44 실제 정적 seed 적용 시험 | +287/−1, 2파일 |
| [#35](https://github.com/minsdevs/jinju-companion-bus/pull/35) | 10/15 · `cdcc4a4` | MIN-53 | Data MIN-60 경계 사례로 공개 요약 대조 | +232, 2파일 |
| [#57](https://github.com/minsdevs/jinju-companion-bus/pull/57) | 10/20 · `4175afb` | MIN-57 | 진주 도착 원천 연결, DEMO 진행 정보 → 하차 알림 | +2067/−47, 25파일 |
| [#58](https://github.com/minsdevs/jinju-companion-bus/pull/58) | 10/20 · `14d9984` | MIN-61 | 호출·본문 크기 제한, 보안·부하 점검, Freeze | +954/−5, 13파일 |
| [#62](https://github.com/minsdevs/jinju-companion-bus/pull/62) | 10/27 · `b00aefc` | MIN-65 | 시험 DB 백업/복구·재연결 회귀, RC 고정 목록 | +357, 3파일 |
| [#63](https://github.com/minsdevs/jinju-companion-bus/pull/63) | 10/27 · `50f0fe1` | MIN-69 | 이 문서의 초안 | +101, 2파일 |
| [#68](https://github.com/minsdevs/jinju-companion-bus/pull/68) | 11/04 · `2f7f762` | MIN-65 | 데모 시연 서버 실행·DEMO 데이터·설정 고정 | +53, 2파일 |

규모는 GitHub가 집계한 추가/삭제 줄 수입니다. ※ #12는 GitHub에 +7071/−52(29파일)로 보이지만, 희원의 mobile DEMO Branch(MIN-41)를 함께 병합한 commit이라 그 내용이 들어 있습니다. 표에는 그 Branch 대비 민석 변경분(`git diff 9bf32d6 0f309a2`)만 적었습니다.

backend 밖에서는 협업 문서·일정 PR 10건을 병합했습니다(MIN-35: #1·#2·#3·#4·#13·#14·#15·#17·#18, MIN-75: #67). 다른 Part(data·mobile·platform)의 코드는 각 담당자의 PR이며 민석의 기여로 세지 않습니다.

## 9. 복구 절차

### 9-1. 서버가 꺼졌을 때 (`bootTestRun`)

`bootTestRun`의 DB는 서버와 함께 사라집니다. 다시 켜면 새 DB라서 **앱에 저장된 옛 토큰이 401이 됩니다**(11/15: `{"code":"UNAUTHORIZED","message":"유효하지 않은 인증 토큰입니다."}`, 새 설치 등록은 201).

1. `./gradlew bootTestRun`으로 다시 켜고 `curl http://localhost:8080/health`가 200인지 봅니다.
2. curl로 시험 중이면 [§2](#2-서버-실행과-요청-재현)의 1)부터 다시 합니다.
3. 휴대폰 앱이면 토큰이 서버 주소별로 저장되므로 `SERVER_PORT=8090 ./gradlew bootTestRun`처럼 포트를 바꿔 새 주소로 연결합니다. 자세한 순서는 [RC_MANIFEST.md §8](RC_MANIFEST.md#8-데모-시연-서버-고정-2026-11-04) "녹화 전 확인과 주의"와 [mobile/SERVER_SETUP.md](../../mobile/SERVER_SETUP.md)에 있습니다.
4. **녹화·시연이 끝날 때까지 서버를 끄지 않는 것**이 가장 안전합니다.

### 9-2. Docker를 못 찾을 때

`Could not find a valid Docker environment`는 서버 문제가 아니라 Docker 연결 위치 문제입니다. Docker가 켜져 있는지 먼저 봅니다. Mac에서 OrbStack을 쓰면 같은 터미널에서 아래를 실행한 뒤 다시 합니다(11/15 이 PC에서 이 설정으로 실행).

```bash
export DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

### 9-3. DB가 잠깐 죽었을 때

서버는 켜 둔 채 DB만 살리면 됩니다. 11/15에 시험 DB 컨테이너를 멈췄다 켜서 확인했습니다.

| 상황 | 실제 결과 |
| --- | --- |
| DB 정지 중 `/health` | 503 `DOWN` (응답까지 30.0초) |
| DB 정지 중 API | 30.0초 뒤 500. 본문은 Spring 기본 형식 `{"timestamp","status":500,"error","path"}` |
| DB 다시 시작 | 약 4초 뒤 health 200, 이후 API 3건 모두 200. 기존 토큰·탑승 그대로 |

끊긴 동안 보낸 요청은 반영되지 않습니다. 사용자가 다시 누르면 되고, 다시 눌러도 중복 저장되지 않습니다([§6](#6-소유권과-중복-제출-방지)).

### 9-4. DB 백업과 복구 (시험 DB, Docker만 있으면 됨)

**운영 DB에 쓰는 절차가 아닙니다.** 아래는 로컬 Docker의 시험 DB로 백업 → 새 DB에 복구 → 복구한 DB로 서버를 켜는 연습입니다. 11/15에 이 명령 그대로 실행했습니다. 비밀번호는 임시 값을 만들어 환경변수로만 쓰고 저장소·채팅에 남기지 않습니다.

```bash
cd backend

# 0) 시험 DB 컨테이너 (이 PC 안에서만 55432로 열림)
export TESTDB_PW=$(uuidgen)
docker run -d --name jinjubus-testdb -e POSTGRES_PASSWORD="$TESTDB_PW" -p 127.0.0.1:55432:5432 postgres:17-alpine
until docker exec jinjubus-testdb pg_isready -h 127.0.0.1 -U postgres; do sleep 1; done   # "accepting connections"가 나올 때까지 기다린다

# 1) 이 DB로 서버 실행(8090). DEMO 노선·도착 fixture를 지정한다
DEMO_ARGS="--spring.flyway.locations=classpath:db/migration,filesystem:src/test/resources/db/demo --jinjubus.demo.arrivals-resource=file:src/test/resources/demo/arrivals.json --jinjubus.demo.vehicles-resource=file:src/test/resources/demo/vehicles.json --jinjubus.data.stale-after=PT2M"
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:55432/postgres SPRING_DATASOURCE_USERNAME=postgres \
  SPRING_DATASOURCE_PASSWORD="$TESTDB_PW" SERVER_PORT=8090 ./gradlew bootRun --args="$DEMO_ARGS"
```

다른 터미널에서 [§2](#2-서버-실행과-요청-재현) "요청 보내기" 블록을 첫 줄만 `B=http://localhost:8090`으로 바꿔 실행해 데이터를 만듭니다. **그 터미널을 닫지 말고**(`$A`·`$B`·`$RIDE`를 6)에서 씁니다) 이어서 합니다.

```bash
# 2) 백업
docker exec jinjubus-testdb pg_dump -U postgres -d postgres -Fc --schema=jinjubus -f /tmp/jinjubus.dump

# 3) 서버를 Ctrl+C로 끈다 (장애 흉내)

# 4) 새 DB에 복구
docker exec jinjubus-testdb createdb -U postgres jinjubus_restore
docker exec jinjubus-testdb pg_restore -U postgres -d jinjubus_restore --exit-on-error /tmp/jinjubus.dump
```

서버를 켰던 터미널에서 복구한 DB로 다시 켭니다.

```bash
# 5) 주소 끝만 jinjubus_restore로 바꿔 다시 실행
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:55432/jinjubus_restore SPRING_DATASOURCE_USERNAME=postgres \
  SPRING_DATASOURCE_PASSWORD="$TESTDB_PW" SERVER_PORT=8090 ./gradlew bootRun --args="$DEMO_ARGS"
```

서버 로그에 `Successfully validated 4 migrations`와 `No migration necessary`가 나오면 구조가 그대로 복구된 것입니다. 요청을 보내던 터미널에서 확인합니다.

```bash
# 6) 복구 전에 받은 토큰과 탑승이 그대로인지
curl -s -H "$A" $B/api/v1/rides/$RIDE                                # 200, "status":"COMPLETED", "submitted":true
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/v1/rides/$RIDE/rating -H "$A" \
  -H "Content-Type: application/json" -d '{"score":2,"reasonCodes":["OTHER"],"otherText":"에어컨이 너무 셌어요"}'   # 200 (새로 저장 안 함)

# 7) 정리: 서버 Ctrl+C 후
docker rm -f jinjubus-testdb
```

11/15 실행 결과: dump 36,980 bytes, `pg_restore` 종료 코드 0, 표 12개의 행 수·내용 md5가 백업 전과 모두 일치, 12개 표 RLS 유지. 복구 DB에서 기존 토큰으로 완료 탑승 200·진행 중 탑승 `RIDING` 유지, 평가 같은 내용 200·다른 내용 409(`rating` 1행 그대로), 같은 `Idempotency-Key` 재전송 200, 다른 설치 404, 진행 중이던 탑승 하차 200·재전송 200, 새 설치 등록 201.

- dump 파일에는 토큰 해시와 평가 글이 들어 있습니다. 컨테이너 밖으로 꺼낼 때(`docker cp jinjubus-testdb:/tmp/jinjubus.dump <저장소 밖 경로>`)는 저장소에 넣지 않습니다.
- 이 방식(`bootRun`)은 진행 확인 스케줄러를 켜지 않아 하차 알림 판단 로그가 나오지 않습니다. 알림까지 보려면 `bootTestRun`을 씁니다.
- 자동으로 같은 일을 확인하려면 `./gradlew test --tests "*BackupRestoreTests"`를 실행합니다(백업 → 스키마 삭제 → 복구 → 같은 토큰으로 동작 확인).
- 별도 시험 DB 서버가 있을 때의 `pg_dump -h …` 명령은 [RC_MANIFEST.md §3](RC_MANIFEST.md#3-시험-db-backup복구-1027)에 있습니다.

### 9-5. 코드·DB 버전을 되돌릴 때

[RC_MANIFEST.md §4](RC_MANIFEST.md#4-migration-순서와-되돌리는-법)를 따릅니다. 요약: Flyway undo는 쓰지 않습니다. 서버를 멈추고 → 받아 둔 dump를 새 DB에 복구하고 → 이전 commit의 jar로 켭니다. 데이터를 살린 채 고쳐야 하면 V3를 새로 만듭니다(합의 없는 DB 변경 금지, 현재 계획 없음). 코드만 되돌릴 때는 병합 commit을 `git revert -m 1 <merge>`한 PR을 만듭니다.

## 10. 검사 기록 (2026-11-15)

실행: Claude Code AI(민석 요청). 환경: macOS 26.6.2(Apple Silicon), OrbStack Docker 29.8.2, Gradle 9.7.1, Java 21 toolchain, `postgres:17-alpine`(PostgreSQL 17.11). 실행한 로컬 commit은 `f2abc20`이고, 최신 main `2c80d5c`와 `backend/`·`contracts/`가 같은 것을 `git diff --stat f2abc20 2c80d5c -- backend contracts`(출력 없음)로 확인했습니다.

| 명령·동작 | 결과 |
| --- | --- |
| `git diff --stat 5fac0e1 2c80d5c -- backend/src/main contracts backend/build.gradle.kts backend/src/test/resources` | 출력 없음. Freeze 이후 서버 코드·계약·빌드 설정·DEMO 데이터 변경 없음 |
| `./gradlew test --rerun` | **245개 통과, 실패 0, 건너뜀 0** (26개 클래스, 15:05:49~15:06:44 KST, `BUILD SUCCESSFUL in 54s`) |
| `./gradlew bootJar --rerun-tasks` → `shasum -a 256` | `c6e7bd4e…fac04d78`. RC_MANIFEST §1과 같음 |
| `shasum -a 256` 계약·migration 3개·DEMO 설정·seed·fixture 2개 | 8개 모두 RC_MANIFEST §1·§8과 같음 (`openapi.yaml` `28ea3159…`) |
| `./gradlew bootTestRun` | V1·V2·demo seed 적용(`Successfully applied 3 migrations`), 8080 시작, health 200 |
| [§2](#2-서버-실행과-요청-재현) 흐름과 오류·소유권·중복 요청을 curl로 | 문서에 적은 상태 코드와 모두 일치([§3](#3-api-openapi-계약)·[§5](#5-탑승-상태-전이)·[§6](#6-소유권과-중복-제출-방지)) |
| 탑승 확인 뒤 서버 로그 | `Ride alert not sent … threshold=2 reason=NO_PUSH_TOKEN` 1줄, `notification_delivery` 1행(`FAILED`/`NO_PUSH_TOKEN`) |
| 시험 DB 직접 조회 | 표 12개, `installation` 해시 32바이트·원문 열 없음, `ride`에 좌표 열 없음, RLS 12/12, `anon`·`authenticated` 권한 없음 |
| 시험 DB에 잘못된 행 넣기(ROLLBACK) | [§4](#4-db-구조-erd) 표의 6건 모두 DB가 거부 |
| 서버 재시작 뒤 옛 토큰 | 401, 새 설치 201 |
| 쿼리 문자열 토큰 / 17KB 본문 / `/env` | 401 / 400 / 404 |
| 서버 로그에서 설치 토큰 값 검색 | 0건. 거부 로그는 `reason·method·path`만 |
| `mobile/scripts/verify-server.ts`·`verify-ride.ts`·`verify-notifications.ts` (`TEST_API_ORIGIN=http://127.0.0.1:8080`) | 세 개 모두 종료 코드 0. 앱의 서버 연결 코드(`mobile/src/serverClient.ts`)로 선택·복구·탑승·하차·평가·다른 설치 404·알림 토큰 204/400 |
| [§9-4](#9-4-db-백업과-복구-시험-db-docker만-있으면-됨) 백업 → 복구 → 재시작 | 위 9-4 결과와 같음 |
| [§9-3](#9-3-db가-잠깐-죽었을-때) DB 정지 → 재시작 | 위 9-3 표와 같음 |
| 이 문서 §2·§9-4의 명령 블록을 문서에서 그대로 꺼내 재실행 | 통과. 첫 시도는 시험 DB가 준비되기 전에 서버가 떠 연결에 실패해, 9-4에 준비 대기(`pg_isready`) 한 줄을 넣은 뒤 다시 실행해 통과 |

- 스크립트 출력의 `"execution": "Codex AI / real local HTTP"`는 스크립트에 고정된 글자입니다. 11/15 실행자는 Claude Code AI입니다.
- 10/27 기록(RC_MANIFEST §5)은 DB 정지 때 `/health`가 "바로 503"이었는데 11/15에는 30.0초 뒤 503이었습니다. 원인은 확인하지 않았습니다.
- 시험에 쓴 컨테이너·dump·임시 토큰 파일은 실행 뒤 삭제했습니다. 운영·Supabase DB는 건드리지 않았습니다.

## 11. 검증 한계와 미실행

발표·인수 때 아래를 구분해서 말합니다.

**확인하지 않은 것(미실행)**

- **실차:** 실제 버스 탑승으로 서버를 확인한 적이 없습니다. 실차 미검증, 재생/DEMO 데이터 기반 시연입니다.
- **LIVE:** 실시간 차량을 확정할 수 없습니다(Data G1 FAIL_FOR_LIVE). LIVE는 진행 정보·하차 알림이 없고 평가는 공개 제외입니다. LIVE 도착은 저장된 공개 응답 재생으로만 시험했고, 11/15에는 LIVE 모드로 켜 보지 않았습니다.
- **최종 앱 화면 검수:** 최종 APK(소스 `33496ad`)를 사람이 눌러 서버와 맞는지 보는 일은 11/15에 하지 않았습니다. 앱의 서버 연결 코드를 스크립트로 돌린 것까지입니다. 앱 설치·화면 확인은 Mobile(MIN-71)·Platform(MIN-68·72) 기록을 따릅니다.
- **운영 DB:** 실제 Supabase 적용·백업은 하지 않았습니다(운영 DB 없음). 복구는 로컬 시험 DB입니다.
- **원격 푸시:** Expo 발송은 기본으로 꺼져 있고 실기기 수신을 확인하지 않았습니다. `SENT`는 Expo 접수이며 기기 수신이 아닙니다.
- **Windows:** 11/15 검사는 macOS에서만 했습니다. Windows `gradlew.bat test`는 10/26 석환 기록(RC_MANIFEST §2)이 있고, `BackupRestoreTests`와 [§9-4](#9-4-db-백업과-복구-시험-db-docker만-있으면-됨) 절차는 Windows에서 실행하지 않았습니다.
- **배포:** HTTPS staging·배포 rollback·Docker 이미지·RC 태그는 만들지 않았습니다(선택 항목). 시연은 로컬 실행입니다.

**알려진 문제**

- **P1(미해결):** DB가 멈추면 API가 최대 30초 뒤 500을 주고, 본문이 계약의 `{code, message}`가 아닌 Spring 기본 형식입니다. 계약에 500 코드가 없어 고치면 API 변경이라 하지 않았습니다. 앱은 "서버 요청 실패"로 보여주고 입력을 유지합니다(RC_MANIFEST §5).
- **P0(소유권 우회·중복 평가·데이터 손상):** 자동 테스트와 11/15 확인 기준 0건입니다.

**근거 없이 비워 둔 값**

운영 조회 주기·캐시 유지·오래된 데이터 기준·선택 만료 시간·GPS 판정 기준은 정하지 않았습니다([API_CONTRACT.md §7](API_CONTRACT.md#7-미확정-값--설정-키와-결정-이슈)). `bootTestRun`의 `PT2M`·`PT10S`는 시연 전용 값입니다. 응답 시간 p95 7~9ms는 10/20 로컬 stub 조건의 값이며 운영 성능이 아닙니다.

## 12. MIN-72에 넘길 요약

- **버전:** 서버·계약·migration·DEMO 데이터는 10/27 RC와 11/04 데모 고정 값 그대로입니다. 11/15에 sha256 9개(jar 포함)를 다시 계산해 모두 일치했습니다. main `2c80d5c` 기준.
- **검사:** `./gradlew test --rerun` 245/245, DEMO 서버 실제 HTTP 흐름, 앱 연결 스크립트 3종, 시험 DB 백업/복구, DB 정지/재시작 모두 11/15 재실행([§10](#10-검사-기록-2026-11-15)).
- **문서:** 서버 설명·재현·복구는 이 문서, 계약은 [`contracts/openapi.yaml`](../../contracts/openapi.yaml), ERD는 [ERD.md](ERD.md), 버전 고정은 [RC_MANIFEST.md](RC_MANIFEST.md).
- **기여 근거:** [§8](#8-민석의-직접-기여-pr)의 backend PR 15건과 협업 문서 PR 10건.
- **잔여:** P0 0건, P1 1건(DB 장애 시 500 형식·30초 대기), 미실행 목록은 [§11](#11-검증-한계와-미실행).
- **표기:** 발표·영상·보고서에 "실차 미검증, 재생/DEMO 데이터 기반 시연". 시연에서 차량 평가 요약이 `NO_RATINGS`로 나오는 것은 DEMO 평가를 공개 집계에서 빼는 설계입니다.

### MIN-69에서 아직 남은 일

- [ ] 민석 본인이 핵심 설계 3가지를 자기 말로 설명([§1](#발표에서-말할-핵심-설계-3가지))
- [ ] 최종 앱(APK)으로 API·DB·평가 흐름을 사람이 확인하고 승인 기록
- [ ] 공식 제출 경로가 정해지면 제출 링크 접근 확인(11/14 기준 경로·시각 미정, MIN-72)
