# Backend

진주동행버스 서버입니다. 담당은 채민석입니다.

설치 토큰 인증, 정류장·노선·도착 조회, 탑승(Ride) 상태 관리, 하차 알림, 차량 평가를 제공합니다. 실시간 데이터(LIVE)는 진주시 버스정보 API와 국토교통부 TAGO 버스위치정보를 쓰고, 시연 데이터(DEMO)로도 같은 흐름을 돌릴 수 있습니다.

| 문서 | 내용 |
| --- | --- |
| [`contracts/openapi.yaml`](../contracts/openapi.yaml) | API 계약 원본 |
| [docs/API_CONTRACT.md](docs/API_CONTRACT.md) | 엔드포인트, 동작 규칙, 오류 코드, 설정 |
| [docs/ERD.md](docs/ERD.md) | DB 구조와 제약 |
| [docs/HANDOVER.md](docs/HANDOVER.md) | 서버 설계 설명, 요청 재현, 복구 절차, 검사 기록 |
| [docs/RC_MANIFEST.md](docs/RC_MANIFEST.md) | 버전 고정, 시험 DB 백업·복구, 시연 서버 설정 |

## 준비물

- JDK 17 이상(Gradle 실행용). 서버는 Java 21로 빌드하며, 없으면 Gradle이 첫 실행 때 내려받습니다.
- Docker. 테스트와 `bootTestRun`이 임시 PostgreSQL을 Docker로 띄웁니다.
- Gradle은 저장소의 `gradlew`를 씁니다.

## 실행

`backend/` 폴더에서 실행합니다. Windows는 `gradlew.bat`을 씁니다.

```bash
./gradlew test          # 전체 테스트
./gradlew bootTestRun   # 서버 + 임시 DB + 시연 데이터 (http://localhost:8080)
```

실제 DB에 연결할 때는 `SPRING_DATASOURCE_URL`·`SPRING_DATASOURCE_USERNAME`·`SPRING_DATASOURCE_PASSWORD`를 넣고 `./gradlew bootRun`을 실행합니다. 서버가 켜지면서 migration을 적용합니다. 환경변수 목록은 [.env.example](.env.example)에 있습니다.

## 실시간 데이터로 실행

공공데이터포털 인증키를 `JINJU_SERVICE_KEY`로 넣고 아래 설정으로 켭니다. 같은 키로 진주시 버스정보 API와 TAGO API를 함께 호출합니다.

```bash
JINJU_SERVICE_KEY=<인증키> \
JINJUBUS_DATA_SOURCE_MODE=LIVE \
JINJUBUS_DATA_STALE_AFTER=PT1M \
JINJUBUS_SOURCE_POSITION=tago \
JINJUBUS_PROGRESS_POLL_ENABLED=true \
JINJUBUS_PROGRESS_POLL_DELAY=PT10S \
JINJUBUS_GPS_EVIDENCE_MAX_DISTANCE_M=100 \
JINJUBUS_GPS_MAX_ACCURACY_M=100 \
./gradlew bootRun
```

시연 서버 DB에는 진주시 노선 207개 계통·정류장 1,985곳을 넣었습니다. seed는 노선별 원본 응답을 `data/seed_static.py --routes ... --stops ...`에 넣어 만들고, 규칙은 [MIN-44](../docs/data/MIN-44.md)에 있습니다. 인증키는 실행 환경에만 두고 저장소에 넣지 않습니다.

## 요청 보내 보기

서버를 켠 상태에서 다른 터미널로 확인합니다.

```bash
B=http://localhost:8080
curl -i $B/health                                    # 200 {"status":"UP"}
curl -i $B/api/v1/rides/1                            # 401 UNAUTHORIZED (토큰 없음)
curl -s -X POST $B/api/v1/installations              # 201, installationId·token
T=<위에서 받은 token>
A="Authorization: Bearer $T"

# 정류장 검색·주변 정류장
curl -G -H "$A" --data-urlencode "query=경상국립대" $B/api/v1/stops
curl -H "$A" "$B/api/v1/stops/nearby?lat=35.1534&lng=128.09852"

# 도착 예정(차량 번호·평점 요약 포함), 노선 경유 정류장
curl -H "$A" $B/api/v1/stops/<stopId>/arrivals
curl -H "$A" "$B/api/v1/routes/<routeId>/stops?direction=0"

# 탑승 선택 → 확인 → 하차 → 평가
curl -X POST -H "$A" -H "Idempotency-Key: $(uuidgen)" -H "Content-Type: application/json" \
  -d '{"boardingRouteStopId":"<탑승>","destinationRouteStopId":"<목적지>","candidateVehicleId":"<vehicleId>"}' $B/api/v1/rides
curl -X POST -H "$A" -H "Content-Type: application/json" -d '{"method":"USER_CONFIRM","deviceLocation":null}' $B/api/v1/rides/<rideId>/board
curl -H "$A" $B/api/v1/rides/<rideId>                # progress: 다음 정류장·남은 정거장
curl -X POST -H "$A" $B/api/v1/rides/<rideId>/complete
curl -H "$A" $B/api/v1/rating-reasons
curl -X POST -H "$A" -H "Content-Type: application/json" \
  -d '{"score":2,"reasonCodes":["DRIVING"]}' $B/api/v1/rides/<rideId>/rating
```

시연 데이터(`bootTestRun`)의 노선은 100·200번, 정류장은 경상국립대 정문·중앙시장·진주역·가좌동 주민센터입니다. 탑승 후 `jinjubus.demo.seconds-per-stop` 간격으로 차량이 한 정류장씩 진행하고, 남은 정거장이 2·1이 되면 하차 알림이 처리됩니다.

## 구조

| 경로 | 내용 |
| --- | --- |
| `src/main/java/.../auth/` | 설치 토큰 인증 필터 |
| `src/main/java/.../installation/` | 설치 등록, 토큰 발급·해시, 푸시 토큰 |
| `src/main/java/.../transit/` | 정류장·노선·도착 조회, 진주시 도착 원천(`JinjuArrivalClient`), 차량 위치 원천(`TagoVehiclePositionSource`, `JinjuBusLocationClient`), 도착 캐시 |
| `src/main/java/.../ride/` | 탑승 상태 전이·소유권·멱등, GPS 보조 근거, 진행 정보(`RideProgressService`), 진행 확인 스케줄러 |
| `src/main/java/.../alert/` | 하차 알림 판단·Expo 발송·재시도 |
| `src/main/java/.../rating/` | 평가 저장, 가중 평점 요약·상세 |
| `src/main/java/.../common/` | 공통 오류 응답, 호출·본문 크기 제한 |
| `src/main/resources/db/migration/` | Flyway migration V1~V4, 권한 회수 콜백 |
| `src/test/` | 계약·API·보안·부하·백업 복구·데이터 정책 테스트, 시연 fixture |

## 보호 장치

- 설치 등록은 접속 주소별 1분 10회, 도착 조회는 설치별 1분 60회를 넘으면 `429 RATE_LIMITED`입니다.
- 16KB보다 큰 요청 본문은 `400 VALIDATION_ERROR`입니다.
- 토큰·푸시 토큰·평가 글은 로그에 남기지 않습니다. 거부된 요청은 `reason=missing|malformed|unknown`만 기록합니다.
- 앱은 DB에 직접 접속하지 않고, 앱용 DB 역할의 권한은 migration마다 회수됩니다.
