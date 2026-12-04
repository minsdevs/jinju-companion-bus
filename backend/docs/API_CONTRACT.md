# API 계약 안내

앱과 서버가 주고받는 요청·응답의 원본은 [`contracts/openapi.yaml`](../../contracts/openapi.yaml)(OpenAPI 3, v1.0.0)입니다. 이 문서는 그 계약을 화면 흐름과 서버 동작 기준으로 풀어 쓴 안내입니다. 서버의 `contract` 테스트가 계약과 실제 응답이 맞는지 검사합니다.

## 1. 엔드포인트

| 요청 | 인증 | 내용 |
| --- | --- | --- |
| `GET /health` | 불필요 | `200 {"status":"UP"}` |
| `POST /api/v1/installations` | 불필요 | 익명 설치 등록, `201 {installationId, token, createdAt}` |
| `PUT`·`DELETE /api/v1/installations/me/push-token` | 필요 | Expo 푸시 토큰 등록·변경·삭제(204) |
| `GET /api/v1/stops?query=` | 필요 | 정류장 이름 검색 |
| `GET /api/v1/stops/nearby?lat=&lng=` | 필요 | 주변 정류장(가까운 순, `distanceM`) |
| `GET /api/v1/stops/{stopId}/arrivals` | 필요 | 도착 예정 버스, 차량 번호와 평점 요약 포함 |
| `GET /api/v1/routes/{routeId}/stops?direction=` | 필요 | 노선·방향의 경유 정류장(목적지 선택) |
| `GET /api/v1/vehicles/{vehicleId}/rating-summary` | 필요 | 차량 평점 요약 |
| `GET /api/v1/vehicles/{vehicleId}/ratings` | 필요 | 차량 평가 상세 |
| `GET /api/v1/rating-reasons` | 필요 | 낮은 점수 사유 목록 |
| `POST /api/v1/rides` | 필요 | 탑승 선택(`Idempotency-Key` 필수) |
| `GET /api/v1/rides/active` | 필요 | 진행 중 이용 복구 |
| `GET /api/v1/rides/{rideId}` | 필요 | 이용 상태와 진행 정보 |
| `POST /api/v1/rides/{rideId}/board` | 필요 | 탑승 확인 |
| `POST /api/v1/rides/{rideId}/complete` | 필요 | 하차 |
| `POST /api/v1/rides/{rideId}/cancel` | 필요 | 취소 |
| `PATCH /api/v1/rides/{rideId}/destination` | 필요 | 내릴 곳 변경 |
| `POST /api/v1/rides/{rideId}/rating` | 필요 | 평가 제출 |

## 2. 화면별 사용 API

| 화면 | API |
| --- | --- |
| 첫 실행 | `POST /installations` |
| 지도·정류장 찾기 | `GET /stops/nearby`, `GET /stops?query=` |
| 도착지·버스 고르기 | `GET /stops/{stopId}/arrivals`, `GET /routes/{routeId}/stops` |
| 탑승 | `POST /rides`, `POST /rides/{id}/board` |
| 탑승 중 | `GET /rides/{id}`(5초마다), `PATCH /rides/{id}/destination` |
| 앱 재실행 | `GET /rides/active` |
| 하차·평가 | `POST /rides/{id}/complete`, `GET /rating-reasons`, `POST /rides/{id}/rating` |
| 하차 알림 | `PUT /installations/me/push-token`, 서버 푸시(`PushRideAlert`) |

## 3. 익명 설치 토큰

회원가입 없이 앱 설치마다 토큰을 발급합니다.

1. 앱이 처음 실행되면 `POST /installations`로 토큰을 받습니다. 토큰은 이때 한 번만 응답에 담깁니다.
2. 앱은 토큰을 기기 보안 저장소(`expo-secure-store`)에 두고, 모든 요청에 `Authorization: Bearer <token>`을 붙입니다.
3. 서버는 토큰 원문을 저장하지 않고 SHA-256 해시만 저장합니다.
4. 토큰이 없거나 형식이 틀리거나 등록되지 않았으면 `401 UNAUTHORIZED`입니다. 거부 로그에는 이유·메서드·경로만 남기고 토큰 값은 남기지 않습니다.

## 4. 공통 표시(`meta`)

| 필드 | 뜻 |
| --- | --- |
| `sourceMode` | `LIVE`(실시간 데이터) / `DEMO`(시연 데이터) |
| `observedAt` | 원천 데이터의 관측 시각 |
| `fetchedAt` | 서버가 원천에서 받은 시각 |
| `freshnessState` | `FRESH` / `STALE` / `UNKNOWN` |
| `notices` | `STALE_DATA`, `VEHICLE_UNCERTAIN` 같은 안내 코드 |

## 5. 도착 정보와 차량

| 항목 | LIVE | DEMO |
| --- | --- | --- |
| 원천 | 진주시 `getBstaArrival` | `demo/arrivals.json` |
| 노선·정류장 | `JINJU:route:<routeNo>:<suptNo>`, `JINJU:stop:<bstaSrvcId>` | fixture ID |
| 도착 예정 | `resdlTime`(초) → `etaSeconds` | fixture |
| 관측 시각 | `timestamp`(KST) → `observedAt` | fixture |
| 차량 | `vhno`(차량 번호)가 있으면 CONFIRMED | fixture |
| 평점 요약 | CONFIRMED 차량에 함께 제공 | 같음 |

같은 정류장에 대한 동시 요청은 원천 호출 한 번으로 묶습니다.

| 원천 응답 | 서버 응답 |
| --- | --- |
| 정상(resultCode 200) | 200, 도착 목록 |
| 데이터 없음(resultCode 100) | 200, 빈 목록 |
| 시간 초과·오류 | 504 `UPSTREAM_TIMEOUT` |
| 원천 429 | 429 `RATE_LIMITED` + `Retry-After` |

## 6. 탑승(Ride) 상태

```text
SELECTED ──board──▶ RIDING ──complete──▶ COMPLETED ──rating──▶ 평가 저장
    │                  │
    └──cancel──▶ CANCELLED ◀──cancel──┘
```

| 요청 | SELECTED | RIDING | COMPLETED | CANCELLED |
| --- | --- | --- | --- | --- |
| `board` | → RIDING | 그대로 200 | 409 | 409 |
| `complete` | 409 | → COMPLETED | 그대로 200 | 409 |
| `cancel` | → CANCELLED | → CANCELLED | 409 | 그대로 200 |
| `destination` | 변경 | 변경 | 409 | 409 |

- 탑승·목적지는 정류장이 아니라 노선의 경유 항목(`routeStopId`)을 가리킵니다. 목적지는 탑승 위치보다 뒤 순서여야 합니다.
- 설치마다 진행 중 이용은 하나입니다. 앱을 다시 열면 `GET /rides/active`로 복구합니다.
- 같은 `Idempotency-Key`와 같은 본문을 다시 보내면 같은 Ride(200)를, 다른 본문이면 409를 돌려줍니다.
- 탑승 확인 때 앱이 보낸 위치는 보조 근거(`gpsEvidence`)로 쓰고, 정류장에서 100m·정확도 100m 기준으로 판정합니다. 좌표와 이동 경로는 저장하지 않습니다.

## 7. 진행 정보와 하차 알림

`GET /rides/{id}`의 `progress`에 다음 정류장과 남은 정거장을 담습니다.

- LIVE: TAGO 버스위치정보에서 차량의 마지막 통과 정류장을 찾고, 도착지 도착 예정 정보로 1정거장까지 보정합니다.
- DEMO: 고정 차량 위치에서 시작해 `seconds-per-stop`마다 한 정류장씩 진행합니다.

진행 확인 스케줄러가 남은 정거장을 보고 하차 알림을 보냅니다.

| 남은 정거장 | 알림 |
| --- | --- |
| 3 이상 | 없음 |
| 2 | 기준 2 알림 한 번 |
| 1 이하 | 기준 1 알림 한 번 |

같은 기준은 `(ride, threshold)` UNIQUE로 한 번만 보냅니다. 발송 실패(429·5xx·통신 오류)는 탑승 중에 최대 3회까지 다시 시도합니다.

## 8. 평가

- 하차(COMPLETED)한 이용만 평가할 수 있고, 이용마다 한 번입니다. 같은 내용 재전송은 200, 다른 내용은 409입니다.
- 1~4점은 사유를 하나 이상 고릅니다: 친절·청결·안전운전·안내·기타. 기타는 1~100자 글을 함께 씁니다.
- 차량 확정(CONFIRMED) 이용의 평가가 공개 평점에 들어갑니다.
- 공개 평점은 `weighted-halflife7-min5-30d-v1`: 최근 30일, 7일 반감기 가중 평균, 5건부터 공개, 소수 첫째 자리 반올림입니다([MIN-60](../../docs/data/MIN-60.md)).

## 9. 오류 코드

| code | HTTP | 의미 |
| --- | --- | --- |
| `VALIDATION_ERROR` | 400 | 입력 값 오류(`fieldErrors`에 항목별 이유) |
| `UNAUTHORIZED` | 401 | 토큰 없음·형식 오류·미등록 |
| `NOT_FOUND` | 404 | 없는 자원 또는 다른 설치의 자원 |
| `CONFLICT` | 409 | 상태상 불가, 진행 중 이용 있음, 같은 키 다른 본문 |
| `RATE_LIMITED` | 429 | 호출 제한(`Retry-After`) |
| `UPSTREAM_TIMEOUT` | 504 | 공공 버스 API 지연·오류 |

## 10. 보안과 부하 점검

| 점검 | 결과 | 테스트 |
| --- | --- | --- |
| 다른 설치의 이용 조회·하차·취소·평가 | 404, 원래 이용 유지 | `SecurityChecksTests`, `RideApiTests`, `RatingApiTests` |
| 토큰 없음·위조·쿼리 토큰 | 401 | `SecurityChecksTests`, `InstallationTokenFilterTest` |
| 앱이 차량·검증 결과를 임의로 지정 | 무시 | `SecurityChecksTests` |
| 하차 전 평가 | 409 | `SecurityChecksTests` |
| 응답·로그의 토큰·인증키 노출 | 0건 | `SecurityChecksTests`, `JinjuArrivalClientTest` |
| 설치 등록 반복 | 접속 주소별 1분 10회 초과 시 429 | `RequestLimitsTest` |
| 도착 조회 반복 | 설치별 1분 60회 초과 시 429 | `RequestLimitsTest` |
| 큰 요청 본문 | 16KB 초과 시 400 | `RequestLimitsTest` |
| 4명 동시 전체 흐름 | 4건 모두 성공, 데이터 섞임 없음 | `LoadChecksTests` |
| 같은 키 탑승·같은 평가 4건 동시 | 각각 1건만 저장 | `LoadChecksTests` |

## 11. 설정

| 키 | 기본값 | 내용 |
| --- | --- | --- |
| `jinjubus.data.source-mode` | `DEMO` | `LIVE` / `DEMO` |
| `jinjubus.data.stale-after` | 없음 | 이 시간보다 오래된 관측은 STALE(시연 서버 `PT1M`) |
| `jinjubus.data.arrival-cache-ttl` | 없음 | 정류장별 도착 결과 재사용 시간 |
| `jinjubus.source.jinju.service-key` | `JINJU_SERVICE_KEY` | 공공데이터포털 인증키(진주시·TAGO 공용) |
| `jinjubus.source.position` | `jinju` | LIVE 차량 위치 원천(`tago` / `jinju`) |
| `jinjubus.live.accept-uncertain-vehicle` | `false` | LIVE에서 차량 번호가 없는 후보도 탑승 차량으로 저장 |
| `jinjubus.progress.poll-enabled`, `poll-delay` | `false` | 진행 확인·하차 알림 스케줄러 |
| `jinjubus.gps.evidence-max-distance-m`, `max-accuracy-m` | 없음 | GPS 보조 판정 기준(시연 서버 100m·100m) |
| `jinjubus.demo.seconds-per-stop` | `0` | DEMO 차량이 한 정류장 진행하는 간격(시연 영상 20초) |
| `jinjubus.push.expo-enabled` | `false` | Expo 푸시 실제 발송 |
| `jinjubus.rating.half-life-days` | `7` | 평점 반감기 |
| `jinjubus.limits.*` | 10 / 60 / 16384 | 등록·도착 조회 분당 횟수, 본문 최대 바이트 |
