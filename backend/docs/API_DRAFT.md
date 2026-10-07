# API 계약 안내 (v1 DRAFT)

> **원본은 [`contracts/openapi.yaml`](../../contracts/openapi.yaml)입니다.** 이 문서는 읽는 순서와 결정·미확정 목록만 정리합니다.
> 상태: `1.0.0-draft.1` (MIN-40, 2026-10-07). 민석·현준·희원 대조(10/08) 후 `1.0.0`으로 올립니다. 계약 변경은 민석 PR → 각 파트 재생성·테스트 순서입니다.

## 1. 지금 서버에 실제로 동작하는 것

| 요청 | 인증 | 응답 |
| --- | --- | --- |
| `GET /health` | 불필요 | `200 {"groups":["liveness","readiness"],"status":"UP"}` |
| `POST /api/v1/installations` | **불필요** (유일한 예외) | `201 {installationId, token, createdAt}`, `Cache-Control: no-store` |
| 그 밖의 `/api` 및 `/api/**` | `Authorization: Bearer <설치 토큰>` | 토큰이 없거나·형식이 틀리거나·등록되지 않았거나·회수되면 `401 UNAUTHORIZED` |

나머지 API는 계약만 있고 구현 전입니다. openapi.yaml의 `x-implemented-in`에 구현할 이슈가 적혀 있습니다(MIN-45·47·49·53).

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
| 지도 홈 | `GET /api/v1/stops/nearby`, `GET /api/v1/stops?query=` | MIN-45 |
| 버스 비교 | `GET /api/v1/stops/{stopId}/arrivals` (평가 요약 포함) | MIN-45 |
| 목적지 선택 | `GET /api/v1/routes/{routeId}/stops?direction=` | MIN-45 |
| 탑승 선택·복구 | `POST /api/v1/rides` (`Idempotency-Key`), `GET /api/v1/rides/active`, `GET /api/v1/rides/{rideId}` | MIN-49 |
| 탑승·하차·취소·목적지 변경 | `POST .../board`, `POST .../complete`, `POST .../cancel`, `PATCH .../destination` | MIN-49 |
| 하차 알림 | `PUT /api/v1/installations/me/push-token`, 푸시 `data` = `PushRideAlert` | MIN-47 |
| 평가 | `GET /api/v1/rating-reasons`, `POST /api/v1/rides/{rideId}/rating` | MIN-53 |
| 차량 평가 보기 | `GET /api/v1/vehicles/{vehicleId}/rating-summary`, `.../ratings` (`routeId` 필수) | MIN-53 |

정상·0건·오류 예시는 openapi.yaml 각 응답의 `examples`에 있습니다. 모든 예시는 계약 테스트가 스키마와 대조합니다.

## 6. MIN-40에서 정한 것 (민석 확인 필요)

01 문서에 없던 세부를 이번에 정했습니다. 바꾸려면 이 표와 openapi.yaml을 같이 고칩니다.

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
| `jinjubus.data.stale-after` | 이 시간보다 오래된 관측은 STALE | 미정 | MIN-43 |
| `jinjubus.ride.selection-expires-after` | SELECTED가 EXPIRED 되는 시간 | 미정 | MIN-43 |
| `jinjubus.gps.evidence-max-distance-m` / `jinjubus.gps.max-accuracy-m` | GPS 근거 판정 거리·정확도 | 미정 | MIN-48·MIN-52 |
| `jinjubus.rating.half-life-days` | 최근 평가 가중치 반감기 | 7 (정책 초기값) | MIN-60 |

정책으로 정해진 값: 공개 최소 5건, 최근 30일, 알림 기준 2·1 정류장 전, 기타 글 100자.

원천 데이터에서 존재·형식이 확인되지 않은 응답 필드는 openapi.yaml에 `x-unconfirmed`로 표시했습니다: `observedAt`, `etaSeconds`, `remainingStops`, `direction`, `vehicle`(차량번호), 정류장 `location`, `progress.currentSequence`. **앱은 이 값들이 null일 때도 동작해야 합니다.**

## 8. 남은 일

- [ ] 10/08 민석·현준·희원 계약 대조 → `1.0.0`
- [ ] 낮은 점수 사유 목록 결정(지금은 OTHER만) → V2 migration으로 추가
- [ ] 설치 등록 남용 방지(호출 제한) → MIN-61
- [ ] 실제 Supabase 적용·Exposed schemas 확인 → 배포 준비 시
