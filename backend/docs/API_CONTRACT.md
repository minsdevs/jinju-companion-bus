# API 계약 안내 (v1)

> **원본은 [`contracts/openapi.yaml`](../../contracts/openapi.yaml)입니다.** 이 문서는 읽는 순서와 결정·미확정 목록만 정리합니다.
> 상태: `1.0.0` (MIN-40, 2026-10-10). Data·Mobile 산출물 재현 대조와 소비자 호환 수정을 반영했습니다. 실제 운행 지원·실기기 확인과는 별개입니다. 계약 변경은 민석 PR → 각 파트 재생성·테스트 순서입니다.

## 1. 지금 서버에 실제로 동작하는 것

| 요청 | 인증 | 응답 |
| --- | --- | --- |
| `GET /health` | 불필요 | `200 {"groups":["liveness","readiness"],"status":"UP"}` |
| `POST /api/v1/installations` | **불필요** (유일한 예외) | `201 {installationId, token, createdAt}`, `Cache-Control: no-store` |
| 그 밖의 `/api` 및 `/api/**` | `Authorization: Bearer <설치 토큰>` | 토큰이 없거나·형식이 틀리거나·등록되지 않았거나·회수되면 `401 UNAUTHORIZED` |
| `GET /api/v1/stops?query=` · `GET /api/v1/stops/nearby` | 필요 | 정류장 검색·근처 정류장 (MIN-45) |
| `GET /api/v1/routes/{routeId}/stops?direction=` | 필요 | 노선·방향의 경유 정류장 occurrence (MIN-45) |
| `GET /api/v1/stops/{stopId}/arrivals` | 필요 | 도착 예정. DEMO fixture, LIVE는 진주 도착 원천(MIN-57, 차량은 항상 UNCERTAIN) (MIN-45) |
| `GET /api/v1/vehicles/{vehicleId}/rating-summary` · `.../ratings` | 필요 | 평가 요약·상세 읽기 (MIN-45) |
| `GET /api/v1/rating-reasons` · `POST /api/v1/rides/{rideId}/rating` | 필요 | 평가 사유 목록·평가 제출 (MIN-53) |
| `PUT` · `DELETE /api/v1/installations/me/push-token` | 필요 | 푸시 토큰 등록·변경(204) / 삭제(204, 없어도 204) (MIN-47). 발송은 진행 확인(MIN-57)과 `expo-enabled` 설정을 따름 |
| `POST /api/v1/rides` · `GET .../active` · `GET .../{rideId}` · `POST .../board`·`complete`·`cancel` · `PATCH .../destination` | 필요 | 탑승 선택·복구·확인·하차·취소·목적지 변경 (MIN-49) |

계약 v1의 API는 모두 구현됐습니다. 실시간 원천(LIVE)·진행 정보·실제 Expo 발송은 아래 각 절의 제한을 따릅니다.

### MIN-57 실제 데이터 연결 (2026-10-20)

계약(API 형식·DB)은 바꾸지 않았습니다. 근거는 Data [MIN-63 인계](../../docs/data/MIN-63.md)·[MIN-52 계산 규칙](../../docs/data/MIN-52.md)·[MIN-48 동시 후보](../../docs/data/MIN-48.md)입니다.

| 단계 | LIVE (`source-mode=LIVE`) | DEMO |
| --- | --- | --- |
| 원천 | 진주 `getBstaArrival`(인증키 `JINJU_SERVICE_KEY`). 같은 정류장 동시 요청은 원천 1회로 묶음 | `demo/arrivals.json` |
| 정규화 | `JINJU:route:<routeNo>:<suptNo>`, `JINJU:stop:<bstaSrvcId>`(MIN-44 seed). seed에 없는 노선은 응답에서 뺌 | fixture 원천 ID |
| 방향·탑승 위치 | drctNm은 쓰지 않음. 이 노선이 정적 seed에서 이 정류장을 **한 번만** 지날 때만 그 방향·occurrence. 두 방향·재방문이면 null | 원천 방향 + seed |
| ETA·남은 정류장 | `etaSeconds` null(resdlTime 단위 미확인), `remainingStops` = resdlBstaCnt 원형 | fixture |
| 차량 | 항상 `UNCERTAIN`. 차량번호가 DB와 같아도 CONFIRMED 아님 → Ride 차량 없음 → 평가는 저장되지만 `publicEligible=false` | fixture의 CONFIRMED만 |
| 관측 시각 | null(`timestamp`=응답일시, 대체 안 함) → `UNKNOWN` | fixture |
| 진행 정보(`progress`) | null. 위치 원천의 방향·관측 시각·차량 신원 미확인(G1 FAIL_FOR_LIVE) | `demo/vehicles.json` |
| 하차 알림 | 진행 정보가 없어 보내지 않음 | 진행 확인 스케줄러가 FRESH·남은 2/1일 때 |

원천 응답 처리:

| 원천 응답 | 서버 응답 |
| --- | --- |
| HTTP 200 + resultCode 200 | 200, 후보 목록 |
| HTTP 200 + resultCode 100 `[101] 요청하신 데이터가 존재하지 않습니다.` | 200, 빈 목록(도착 0분·다른 차량으로 채우지 않음) |
| 연결·응답 시간 초과(`request-timeout`, 기본 20초 안전 상한) | 504 `UPSTREAM_TIMEOUT` |
| 그 밖의 resultCode·HTTP 오류·해석 불가·인증키 없음 | 504 `UPSTREAM_TIMEOUT` |
| HTTP 429 | 429 `RATE_LIMITED` + `Retry-After` |

실패는 저장하지 않아 다음 요청이 원천을 다시 부릅니다(복구 후 재조회). 원천 장애 중에도 Ride는 그대로이며 중복 Ride·평가·과거 알림 재발송은 생기지 않습니다. 인증키는 요청 주소에만 넣고 로그·오류 메시지에 남기지 않습니다.

진행 정보(DEMO, `RideProgressService`): RIDING이고 차량이 정해진 Ride만. 선택 차량만 차량번호로 찾고, 원천 위치의 노선·방향이 Ride와 같고 원천 정류장이 occurrence 하나로 정해질 때만 `currentSequence`(재방문은 원천 순서 필요). `remainingStops` = 목적지 순서 − 현재 순서, 목적지를 지나면 null(0으로 보정하지 않음). 차량 소실·방향 불일치·순서 모호 → `VEHICLE_UNCERTAIN`, 오래된 관측 → `STALE_DATA`. 다른 차량으로 바꾸거나 자동 완료·취소하지 않습니다. 위치 점프·역행의 숫자 기준은 미정이라 쓰지 않고, 같은 기준 알림은 UNIQUE로 한 번만 나갑니다.

시험: `./gradlew test --tests '*JinjuArrivalClientTest' --tests '*LiveArrivalCacheTest' --tests '*LiveSourceApiTests' --tests '*RideProgressTests'`. 저장된 실제 공개 응답(`data/fixtures`)을 로컬 HTTP 서버로 재생하는 **고정자료 재생**이며 실제 LIVE 실차 성공이 아닙니다.

### MIN-61 보안·부하 점검과 Freeze 기준 (2026-10-20)

계약(API 형식)·DB migration 변경은 없습니다. 429는 계약에 이미 선언된 두 곳에만 씁니다.

| 점검 | 결과 | 시험 |
| --- | --- | --- |
| 다른 설치의 Ride 조회·하차·취소·평가 | 404, 원래 Ride 유지 | `SecurityChecksTests`, `RideApiTests`, `RatingApiTests` |
| 토큰 없음·형식 위조·없는 토큰·쿼리 토큰 | 401 | `SecurityChecksTests`, `InstallationTokenFilterTest` |
| 임의 차량·검증 결과 지정(추가 필드, UNCERTAIN 후보, NFC 주장) | 무시·저장 안 함·NFC 400 | `SecurityChecksTests`, `LiveSourceApiTests` |
| 완료 전 평가 | 409 | `SecurityChecksTests` |
| 기타 글 길이·공백·제어문자, 응답·로그 비노출 | 기존 MIN-53 규칙 유지 | `RatingApiTests` |
| health·actuator·오류 본문의 내부 정보, 로그의 설치 토큰·푸시 토큰·원천 키 | 노출 0건 | `SecurityChecksTests`, `JinjuArrivalClientTest` |
| **설치 등록 반복** (수정 전 무제한) | 접속 주소별 1분 `registrations-per-minute`(기본 10) 초과 시 429 + Retry-After | `SecurityChecksTests`, `RequestLimitsTest` |
| **도착 조회 반복** (수정 전 무제한) | 설치별 1분 `arrivals-per-minute`(기본 60) 초과 시 429 + Retry-After | 같음 |
| **큰 요청 본문** (수정 전 8KB 본문으로 Ride 생성됨) | `max-request-bytes`(기본 16KB) 초과 시 읽기 전 400 VALIDATION_ERROR, 길이 미표시 본문은 읽는 중 400 | 같음 |
| 4인 동시 전체 흐름(등록→도착→선택→탑승→하차→평가) | 4건 모두 성공, 설치·Ride·평가 섞임 없음 | `LoadChecksTests` |
| 같은 키 Ride 생성·같은 평가 4건 동시 | 각각 1건만 저장(201 1회, 나머지 200) | `LoadChecksTests` |
| 원천 timeout·오류·429·복구, 동시 조회 묶음 | MIN-57 표와 같음 | `LiveSourceApiTests`, `LiveArrivalCacheTest` |

호출 제한 값은 남용을 막는 초기 보호값이며 사용량 측정으로 정한 값이 아닙니다. 서버 메모리의 1분 고정 창이라 재시작하면 초기화되고, 서버를 여러 대로 늘리면 대수만큼 느슨해집니다. 테스트·bootTestRun은 `src/test/resources/config/application.properties`에서 제한을 크게 풉니다.

**응답 시간 실측 (2026-10-20, 내부 목표 p95 500ms):** Apple M1 Max·로컬 Docker PostgreSQL·실제 HTTP(임의 포트), LIVE 도착 조회 4 클라이언트 × 50회, 원천 stub 지연 200ms(저장된 35005 응답), 측정 전용 `arrival-cache-ttl=PT5S`, 첫 조회 캐시 미스 포함. 3회 측정에서 p50 4~5ms·**p95 7~9ms**·최대 215~221ms(첫 미스)·원천 호출 1회/200조회. 이 PC·조건의 값이며 실제 공공 API 지연·운영 서버·TTL 미설정(동시 요청만 묶음) 상태의 성능은 측정하지 않았습니다. staging·실제 공공 API 부하 시험은 하지 않았습니다(공공 API 과호출 금지).

**평가 정책 (MIN-60):** Data 검증 결과 기존 `weighted-halflife7-min5-30d-v1`(7일 반감기·5건·최근 30일 경계 포함·HALF_UP)을 유지합니다. 서버 값 변경 없음, `RatingSyntheticCasesTests`(Data 20사례)·`RatingPolicyCasesTest`(손계산 6사례) 통과.

**Freeze 기준 (10/23 새 기능 중단):** main의 `./gradlew test` 전체 통과, 위 점검 0건, 계약·migration 변경 없음. 이후 backend 변경은 MIN-65(전체 테스트에서 나온 서버 오류 수정)로만 하고 새 기능·새 라이브러리는 추가하지 않습니다.

**알려진 한계:** LIVE 차량 미확정·LIVE 진행 정보/하차 알림 없음(MIN-57), 운영 polling/TTL/stale/timeout 미정(MIN-43), 위치 점프 숫자 기준 없음, iOS 원격 푸시·실기기 수신 미검증(MIN-59), 실제 공공 API·실차 미실행.

**되돌리는 법:** 호출 제한이 문제면 재배포 없이 환경변수 `JINJUBUS_LIMITS_REGISTRATIONS_PER_MINUTE`·`JINJUBUS_LIMITS_ARRIVALS_PER_MINUTE`·`JINJUBUS_LIMITS_MAX_REQUEST_BYTES`를 키웁니다. 코드 전체를 되돌리려면 MIN-61 병합 commit을 `git revert -m 1 <merge>`로 되돌린 PR을 만듭니다(DB 변경이 없어 migration 되돌림은 필요 없음).

### MIN-53 평가 저장 (2026-10-12)

- 자기 설치의 **COMPLETED** Ride만, Ride당 1회. 다른 설치·없는 Ride `404`, 완료 전·취소·만료 `409`.
- 점수 1~5 정수(4.5 등 `400`). 1~4점은 사유 1개 이상, 5점은 사유 없음. 사유는 `GET /rating-reasons`의 코드만, 중복 금지.
- 기타 글: OTHER를 고른 경우만, 앞뒤 공백을 뺀 1~100자(공백만이면 글 없음), 줄바꿈·제어문자 `400`. 비공개 저장, 응답·공개 화면·로그에 없음(`hasOtherText`만).
- 같은 내용 재전송(공백 차이 포함)은 처음 저장본 `200`, 다른 내용 `409`. 동시 요청도 한 건만 저장됩니다. 평가는 rideId로 묶여 새 Ride·평가를 만들지 않습니다.
- 공개 자격: DEMO → `DEMO_DATA`, 차량 CONFIRMED 아님·차량 없음 → `VEHICLE_NOT_CONFIRMED`(저장은 하고 공개 집계 제외).
- 집계 정책 `jinjubus.rating.policy-version=weighted-halflife7-min5-30d-v1`: 반감기 7일(초기 정책, MIN-60 검토), 5건부터 점수, 최근 30일(경계 포함). 반감기·기준을 바꾸면 버전도 올립니다. 손계산 사례: `src/test/resources/rating/weighted-score-cases.json`.


### MIN-47 서버 하차 알림 (2026-10-12)

진행 정보(남은 정류장 수)를 받을 때마다 `RideAlertService.onProgress(rideId, remainingStops, freshness)`가 판단합니다. MIN-57부터 진행 확인 스케줄러(`jinjubus.progress.poll-enabled`)가 진행 중 Ride의 진행 정보를 넘깁니다. LIVE는 진행 정보가 없어 알림이 나가지 않고, DEMO만 고정 위치로 동작합니다.

| 조건 | 결과 |
| --- | --- |
| Ride가 RIDING 아님(선택·종료·취소·만료) | 보내지 않음 |
| 진행 정보가 FRESH 아님(관측 시각 없음·오래됨) 또는 남은 수 모름 | 보내지 않음 |
| 남은 3 이상 | 보내지 않음 |
| 남은 2 | 기준 2 한 번 |
| 남은 1 이하 | 기준 1 한 번. 기준 2가 없었으면 2는 SKIPPED(3→1은 1만) |
| 같은 기준 재관측·동시 관측 | (ride, threshold) UNIQUE로 한 번만 |
| 푸시 토큰 없음·무효 | FAILED `NO_PUSH_TOKEN`, 재시도 안 함 |
| DeviceNotRegistered | 토큰 무효 표시, 재시도 안 함(앱이 다시 PUT하면 해제) |
| 429·5xx·통신 오류·MessageRateExceeded | FAILED, RIDING인 동안 `max-attempts`(기본 3)까지 재시도. 더 급한 기준 1이 생기면 기준 2는 SKIPPED |

- 발송 `data`는 계약 `PushRideAlert`와 같습니다. `SENT`는 Expo 접수(ticket)이며 기기 수신 확인이 아닙니다. receipt 확인은 아직 없습니다(MIN-59).
- 실제 Expo 발송은 `jinjubus.push.expo-enabled=false`(기본)로 꺼져 있습니다. 재시도 스케줄러도 `jinjubus.push.retry-enabled=false`(기본).
- 로그에는 rideId·기준·결과 코드만 남기고 푸시 토큰은 남기지 않습니다.
- 시험 방법(MIN-68): `./gradlew test --tests '*RideAlertServiceTests' --tests '*ExpoPushSenderTest'`. 실기기 수신은 MIN-59에서 `expo-enabled=true`로 확인합니다.


### MIN-49 탑승(Ride) 상태 전이 (2026-10-12)

| 요청 | SELECTED | RIDING | COMPLETED | CANCELLED | EXPIRED |
| --- | --- | --- | --- | --- | --- |
| `board` | → RIDING | 그대로 200 | 409 | 409 | 409 |
| `complete` | 409 (탑승 전) | → COMPLETED | 그대로 200 | 409 | 409 |
| `cancel` | → CANCELLED | → CANCELLED | 409 | 그대로 200 | 409 |
| `destination` | 변경 | 변경 | 409 | 409 | 409 |
| 시간 경과 | → EXPIRED (`selection-expires-after` 설정 시) | 변하지 않음 | - | - | - |

- 다른 설치의 Ride는 모든 요청에서 `404`. 진행 중 Ride는 설치당 1개(새 선택 `409`). 앱 재실행 후 `GET /rides/active`로 복구합니다.
- `Idempotency-Key`(UUID) 필수. 같은 키·같은 본문은 처음 Ride를 `200`(끝난 Ride여도), 다른 본문은 `409`. 동시에 같은 요청이 와도 Ride는 1개입니다.
- 상태 변경은 "현재 상태가 허용될 때만" 한 번의 UPDATE로 처리해 동시 `complete`도 한 번만 적용됩니다(`endedAt` 하나).
- 목적지: 같은 노선·방향에서 탑승 정류장보다 뒤 순서만. 다른 노선·방향·앞 순서는 `400`, 없는 ID는 `404`.
- 차량: `candidateVehicleId`는 서버가 원천 도착에서 같은 노선·방향·탑승 위치의 **CONFIRMED 후보**로 다시 확인될 때만 저장합니다. 원천 실패·불확실·목록에 없음이면 차량 없이 만듭니다(평가는 공개 집계 제외).
- 탑승 확인: `USER_CONFIRM`만 받습니다(`NFC`는 P1이라 `400`). 확인된 차량이 있으면 `CONFIRMED`, 없으면 `UNCERTAIN`. GPS는 보조 근거로만 저장하며(좌표 저장·로그 없음, 거리·정확도 정수 m만), 가까워도 `CONFIRMED`로 올리지 않고 반대 근거(`CONTRADICTS`)면 `UNCERTAIN`으로 낮춥니다.
- GPS 판정 기준(`jinjubus.gps.*`)이 비어 있으면(MIN-48 전) 위치가 있어도 `INCONCLUSIVE`, 위치가 없으면 `UNAVAILABLE`.
- 목적지 통과·차량 정보 소실만으로 자동 완료·취소하지 않습니다. 중간 하차도 `complete`, 잘못 고른 버스는 `cancel`.
- `progress`는 MIN-57부터 DEMO에서 차량이 정해진 RIDING일 때만 값이 있습니다. LIVE·차량 없음·원천 실패면 RIDING이어도 `null`입니다(남은 정류장 수를 추측하지 않음).
- `rating`: COMPLETED이고 아직 평가 전이면 `canSubmit: true`. `publicEligible`은 LIVE·차량 CONFIRMED일 때만 true, COMPLETED 전에는 null. 취소·만료 Ride는 평가 대상이 아닙니다.
 openapi.yaml의 `x-implemented-in`은 계약 문서 기준 담당 이슈이며, 평가 요약·상세 읽기 경로는 MIN-45 범위에서 먼저 구현했습니다.

### MIN-45 조회 API 동작 규칙 (2026-10-12)

- 서버는 `jinjubus.data.source-mode`(기본 `DEMO`) 한 종류의 데이터만 보여줍니다. 정류장·노선·차량 조회가 LIVE와 DEMO를 섞지 않고, 다른 종류의 ID는 `404`입니다.
- ID는 서버 DB의 불투명 문자열입니다. 형식이 맞지 않는 ID도 `404 NOT_FOUND`입니다. 필수 쿼리 누락·범위 밖 값은 `400 VALIDATION_ERROR`와 `fieldErrors` 1개입니다.
- 정류장 검색: 앞뒤 공백 제거 후 1~30자, 이름 부분 일치(`%`·`_`는 글자 그대로). 완전 일치 → 앞부분 일치 → 이름순. `distanceM`은 null입니다.
- 근처 정류장: 반경 50~1000m(기본 500), 좌표 없는 정류장은 제외, 가까운 순, 거리는 반올림한 m. 기기 위치는 저장·로그하지 않습니다.
- 경유 정류장: `stop_sequence` 순. 같은 정류장을 다시 지나면 `routeStopId`가 다릅니다. 노선에 없는 방향은 `404`. 방향 `label`은 원천 표시 문구가 확인되지 않아 null입니다(MIN-44).
- 도착 예정은 원천 값을 DB로 다시 확인합니다.
  - DB에 없는 노선(미지원 노선)의 도착은 빼고, DB에 없는 방향 값은 `direction: null`·`boardingRouteStopId: null`입니다.
  - `boardingRouteStopId`는 검증된 노선·방향에서 이 정류장 occurrence가 하나로 정해질 때만 줍니다. 두 번 지나는데 원천이 순서를 알려주지 않으면 null입니다(첫 occurrence로 대체하지 않음).
  - DB에 없는 차량은 `vehicle: null`이며 `CONFIRMED`도 `UNCERTAIN`으로 낮춥니다. `ratingSummary`는 `CONFIRMED`에만 붙습니다.
  - 정렬: 같은 노선·방향끼리 묶고, 묶음은 가장 빠른 ETA 순, 묶음 안은 ETA 순, ETA 모름은 뒤입니다. 음수 ETA·남은 정류장은 null로 바꿉니다.
  - `jinjubus.data.stale-after`가 비어 있으면(MIN-43 미정) 관측 시각이 있어도 `UNKNOWN`입니다. 값을 정하면 초과 시 `STALE` + `STALE_DATA`. 확인되지 않은 차량 후보가 있으면 `VEHICLE_UNCERTAIN`.
  - 원천 지연·실패는 `504 UPSTREAM_TIMEOUT`, 원천 호출 제한은 `429 RATE_LIMITED` + `Retry-After`입니다.
- 평가 요약·상세 읽기: LIVE·완료·차량 CONFIRMED·`public_eligible` 평가만, 최근 30일(경계 포함), 5건부터 점수(소수 첫째 자리 반올림), w = 2^(-경과일/반감기). 5건 미만이면 `reasonCounts`도 비우며 기타 글은 읽지 않습니다. 저장·공개 자격 판정·30일 경계의 최종 검증은 MIN-53입니다.

## 2. 익명 설치 토큰 흐름

1. 앱 첫 실행 → `POST /api/v1/installations`
2. 서버가 32바이트 난수 토큰을 만들고 **SHA-256 해시만** DB에 저장, 응답으로 토큰을 **한 번만** 돌려줍니다.
3. 앱은 토큰을 기기 보안 저장소에 보관하고 모든 `/api` 호출에 `Authorization: Bearer <token>`을 붙입니다.
4. 서버는 해시로 설치를 찾고, Ride·평가는 **자기 설치 소유일 때만** 보이게 합니다. 다른 설치의 것은 없는 것과 같은 `404 NOT_FOUND`.
5. 재설치 등으로 토큰을 잃으면 새로 등록합니다. 이전 설치의 Ride·평가는 이어지지 않습니다.

토큰 형식: base64url(패딩 없음) 43자 `[A-Za-z0-9_-]{43}`. 스킴 `Bearer`는 대소문자 무관.

## 3. 오류와 "일부 기능 축소" 구분

오류 본문은 항상 `{ "code", "message", "fieldErrors"? }`입니다. 앱은 `code`로 분기합니다.

| code | HTTP | 의미 |
| --- | --- | --- |
| VALIDATION_ERROR | 400 | 입력 값 오류 (`fieldErrors`에 항목별 이유) |
| UNAUTHORIZED | 401 | 토큰 없음·형식 오류·미등록·회수 (**구현됨**) |
| NOT_FOUND | 404 | 없음 또는 다른 설치의 자원 |
| CONFLICT | 409 | 상태상 불가, 진행 중 Ride 있음, 같은 키 다른 본문, 다른 내용 재평가 |
| RATE_LIMITED | 429 | 호출 제한 (`Retry-After`) |
| UPSTREAM_TIMEOUT | 504 | 공공 버스 API 지연·실패 |
| FORBIDDEN | 403 | 예약(현재 사용 안 함) |

`STALE_DATA`·`VEHICLE_UNCERTAIN`은 **오류가 아닙니다.** `200` 응답의 `meta.notices`에 들어가며, 앱은 화면을 유지한 채 안내만 보여줍니다.

## 4. 공통 데이터 표시 (`meta`)

| 필드 | 뜻 |
| --- | --- |
| `sourceMode` | `LIVE` 실제 / `DEMO` 시연. DEMO는 실제 운행처럼 보여주지 않음 |
| `observedAt` | 원천이 알려준 관측 시각. **없으면 null** (수신 시각으로 채우지 않음) |
| `fetchedAt` | 서버가 원천에서 받은 시각 |
| `freshnessState` | `FRESH` / `STALE` / `UNKNOWN`(원천 시각 없음) |
| `notices` | `STALE_DATA`, `VEHICLE_UNCERTAIN` |

## 5. 앱 흐름별 API

| 화면 | API | 이슈 |
| --- | --- | --- |
| 첫 실행 | `POST /api/v1/installations` | MIN-40 ✅ |
| 지도 홈 | `GET /api/v1/stops/nearby`, `GET /api/v1/stops?query=` | MIN-45 ✅ |
| 버스 비교 | `GET /api/v1/stops/{stopId}/arrivals` (평가 요약 포함) | MIN-45 ✅ (DEMO) |
| 목적지 선택 | `GET /api/v1/routes/{routeId}/stops?direction=` | MIN-45 ✅ |
| 탑승 선택·복구 | `POST /api/v1/rides` (`Idempotency-Key`), `GET /api/v1/rides/active`, `GET /api/v1/rides/{rideId}` | MIN-49 ✅ |
| 탑승·하차·취소·목적지 변경 | `POST .../board`, `POST .../complete`, `POST .../cancel`, `PATCH .../destination` | MIN-49 ✅ |
| 하차 알림 | `PUT`·`DELETE /api/v1/installations/me/push-token` ✅, 푸시 `data` = `PushRideAlert` (발송은 구현됨·기본 꺼짐, 위 MIN-47 절) | MIN-47 |
| 평가 | `GET /api/v1/rating-reasons`, `POST /api/v1/rides/{rideId}/rating` | MIN-53 ✅ |
| 차량 평가 보기 | `GET /api/v1/vehicles/{vehicleId}/rating-summary`, `.../ratings` (`routeId` 필수) | MIN-45 ✅ |

정상·0건·오류 예시는 openapi.yaml 각 응답의 `examples`에 있습니다. 모든 예시는 계약 테스트가 스키마와 대조합니다.

## 6. MIN-40 계약 결정

민석/backend의 진행 위임에 따라 기존 8개 결정을 유지합니다. 변경할 때는 이 표와 openapi.yaml을 같이 고칩니다.

1. 다른 설치의 Ride·평가 → `404 NOT_FOUND`(존재 여부 숨김). `NOT_FOUND` 코드 추가, `FORBIDDEN`은 예약.
2. `STALE_DATA`·`VEHICLE_UNCERTAIN`은 오류가 아닌 `meta.notices`.
3. 설치당 진행 중 Ride 1개. 있으면 새 선택은 `409`.
4. 5점은 사유 없음, 1~4점은 사유 1개 이상. 같은 내용 재전송은 `200`(처음 저장본), 다른 내용은 `409`.
5. Ride 생성 멱등성은 `Idempotency-Key` 헤더(UUID).
6. API 추가: `GET /api/v1/rides/active`(복구용), `GET /api/v1/rating-reasons`(사유 문구를 앱에 고정하지 않기).
7. 근처 정류장 반경 기본 500m·최대 1000m (화면 값, 조정 가능).
8. 평가 응답·공개 화면에 기타 글을 돌려주지 않음(`hasOtherText`만).

## 7. 미확정 값 — 설정 키와 결정 이슈

정해지지 않은 수치는 코드에 고정하지 않고 아래 설정 키로 읽습니다(구현 이슈에서 추가).

| 설정 키 | 내용 | 현재 | 결정 이슈 |
| --- | --- | --- | --- |
| `jinjubus.data.source-mode` | 서버가 보여줄 데이터 종류(LIVE/DEMO) | `DEMO`. LIVE는 진주 도착 원천(MIN-57) | MIN-52·MIN-57 |
| `jinjubus.data.stale-after` | 이 시간보다 오래된 관측은 STALE | 미정 → 비어 있으면 UNKNOWN. bootTestRun만 `PT2M`(시연 전용) | MIN-43 |
| `jinjubus.data.arrival-cache-ttl` | LIVE 도착 결과를 정류장별로 재사용하는 시간 | 미정 → 비어 있으면 동시 요청만 원천 1회로 묶음 | MIN-43 |
| `jinjubus.source.jinju.service-key` / `base-url` / `request-timeout` | 진주 원천 인증키(`JINJU_SERVICE_KEY`)·주소·연결 안전 상한 | 키 없음(LIVE 도착 504)·공식 주소·20초(Data 수집 도구와 같은 값, 운영 검증 아님) | MIN-57·MIN-43 |
| `jinjubus.progress.poll-enabled` / `poll-delay` | 진행 확인 → 하차 알림 판단 주기 | 꺼짐, 간격 미정. bootTestRun만 켬·`PT10S`(시연 전용) | MIN-43·MIN-57 |
| `jinjubus.demo.arrivals-resource` | DEMO 도착 fixture 위치 | 비어 있음(0건). bootTestRun은 `classpath:demo/arrivals.json` | MIN-44 seed 후 교체 |
| `jinjubus.demo.vehicles-resource` | DEMO 차량 위치 fixture 위치 | 비어 있음(progress null). bootTestRun은 `classpath:demo/vehicles.json` | MIN-57 |
| `jinjubus.ride.selection-expires-after` | SELECTED가 EXPIRED 되는 시간 | 미정 → 비어 있으면 만료 없음 | MIN-43 |
| `jinjubus.gps.evidence-max-distance-m` / `jinjubus.gps.max-accuracy-m` | GPS 근거 판정 거리·정확도 | 미정 → 비어 있으면 INCONCLUSIVE | MIN-48·MIN-52 |
| `jinjubus.limits.registrations-per-minute` / `arrivals-per-minute` / `max-request-bytes` | 설치 등록(주소별)·도착 조회(설치별) 1분 호출 수, 요청 본문 최대 크기 | 10 / 60 / 16384 (초기 보호값) | MIN-61 |
| `jinjubus.rating.half-life-days` | 최근 평가 가중치 반감기 | 7 (정책 초기값) | MIN-60 |
| `jinjubus.rating.policy-version` | 집계 정책 이름(반감기·기준 변경 시 올림) | `weighted-halflife7-min5-30d-v1` | MIN-60 |

정책으로 정해진 값: 공개 최소 5건, 최근 30일, 알림 기준 2·1 정류장 전, 기타 글 100자.

원천별 매핑 또는 실제 운행 사용 조건이 미확정인 값은 openapi.yaml의 x-unconfirmed와 Data 이슈로 추적합니다. 관측 시각이 없으면 UNKNOWN이며 수신·수정 시각으로 대체하지 않습니다. Arrival의 direction·boardingRouteStopId도 미확인이면 null입니다. 정적 RouteStops와 Ride 생성의 필수 식별자는 완화하지 않습니다.

## 8. 2026-10-10 산출물 대조와 v1 결정

민석/backend의 진행 요청 및 mobile 필수 호환 수정 승인 범위에서 수행했습니다. 다른 담당자의 대면 승인·실기기 검증을 대신했다는 뜻은 아닙니다.

- Data: [PR #11](https://github.com/minsdevs/jinju-companion-bus/pull/11) be76a5a에 포함된 MIN-37·39·43 원본을 재생했습니다. 테스트 43개 통과, 프로필·재조회·차량 사례·시간 통계·quota의 출력 5개가 저장본과 구조적으로 일치했습니다.
- 정상 원천 ID 후보·도착 누락·복수 차량을 대조했습니다. ID가 맞아도 독립 실차 정답이 없어 UNCERTAIN, 공개 평가 불가입니다. Jinju resdlTime의 단위, 관측 시각, 방향 코드 대응, 운영 임계값은 미확정으로 유지합니다.
- MIN-43 G1은 FAIL_FOR_LIVE입니다. 정적 자료·DEMO만 검증됐습니다. 30초 수집 간격·응답 지연을 운영 polling/stale/만료 기본값으로 사용하지 않습니다.
- Mobile: [PR #10](https://github.com/minsdevs/jinju-companion-bus/pull/10) 9bf32d6의 DEMO와 [PR #9 화면 흐름](https://github.com/minsdevs/jinju-companion-bus/blob/59b3134/mobile/SCREEN_FLOW.md)을 실제 웹 화면으로 대조했습니다. 계약 변경에 따른 null 처리·선택 기준·타입 재생성을 함께 반영했습니다.
- 방향 또는 탑승 occurrence가 없으면 null로 응답하고 선택을 막습니다. 메뉴는 두 값이 확인된 도착 후보에서만 만들며, 없으면 정류장을 유지하고 새로고침·정류장 변경을 제공합니다. 이미 선택한 탑승 위치를 기준으로 목적지 순서를 검사합니다.
- 저평점 사유는 확인된 OTHER(기타)만 유지합니다. 새 사유를 임의로 만들지 않았으며 DB V1은 변경하지 않습니다. 추후 확정 목록 추가는 새 migration과 MIN-53 계약 갱신으로 처리합니다.

### 실행한 검증

- Backend ./gradlew test --rerun: 47개 통과. 추가한 null/최신성/불확실 차량 평가 회귀 3개는 수정 전 실패, 수정 후 통과했습니다.
- bootTestRun + 실제 HTTP: health 200, 설치 2건 201·서로 다른 토큰/ID·no-store, 무토큰/잘못된 토큰 401, 유효 토큰의 미구현 Ride 경로 404, /env 404.
- Mobile: 계약 타입 재생성·typecheck·13개 테스트·웹 export 통과. 320px Chrome에서 미확인 방향/탑승 위치의 메뉴·선택 차단, 정상 선택→탑승→하차→평가, 탑승 위치 목적지 거부, 오프라인 입력 보존/DEMO 재시도를 직접 확인했습니다. 페이지 오류 0건.

### 다른 완료 조건과 구분할 것

- MIN-42 실기기 설치·서명, OS 큰 글자·안전 영역, 실제 GPS·푸시·지도·HTTP 연결·응답 유실은 미검증입니다. 웹 DEMO 통과로 이 이슈들을 Done 처리하지 않습니다.
- 플랫폼 담당자의 계정 접근·Docker 준비 확인과 Linear 최신 상세 댓글은 이 세션에서 직접 확인하지 못했습니다.
- MIN-45·47·49·53의 실제 API 구현, MIN-48·52 실차 판정, MIN-61 등록 호출 제한(2026-10-20 적용), 실제 Supabase 적용은 해당 이슈에서 검증합니다.
