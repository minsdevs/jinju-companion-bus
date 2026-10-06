# API 초안 (DRAFT)

> **임시 문서입니다.** MIN-36(10/06)에서 작성한 초안이며, 이름·필드·경로는 [MIN-40](https://linear.app/minsdevs/issue/MIN-40)의 `contracts/openapi.yaml`에서 확정합니다. Data 파트가 검증하지 않은 필드·차량 ID·응답 구조는 여기서 정하지 않습니다.

## 1. 현재 실제로 동작하는 것

| 요청 | 인증 | 응답 |
| --- | --- | --- |
| `GET /health` | 불필요 | `200 {"groups":["liveness","readiness"],"status":"UP"}` |
| `/api` 및 `/api/**` 전체 | `Authorization: Bearer <설치 토큰>` | 토큰이 없거나 틀리면 `401 UNAUTHORIZED` |

토큰 저장소가 아직 없어 **형식이 맞는 토큰도 지금은 모두 401**입니다. 실제 확인은 MIN-40/MIN-49에서 구현합니다.

## 2. 익명 설치 토큰 흐름 (초안)

회원가입·로그인은 없습니다. 앱 설치 단위로 서버가 비밀 토큰을 발급합니다.

1. 앱 첫 실행 → `POST /api/v1/installations` (인증 없이 호출 가능한 유일한 API 후보)
2. 서버가 32바이트 난수 토큰을 만들고 **해시만 DB에 저장**합니다. 응답으로 `installationId`와 `token`을 **한 번만** 돌려줍니다.
3. 앱은 토큰을 기기의 보안 저장소에 보관합니다(저장 방식은 mobile 담당).
4. 이후 모든 `/api` 호출에 `Authorization: Bearer <token>`을 붙입니다.
5. 서버는 토큰 해시로 `installationId`를 찾고, Ride·평가는 **자기 installationId 소유일 때만** 조회·수정할 수 있게 검사합니다.

토큰 형식 초안은 base64url(패딩 없음) 43자입니다(`[A-Za-z0-9_-]{43}`). 스킴 이름 `Bearer`는 대소문자를 구분하지 않습니다.

금지 사항: installationId(UUID)만 보내면 접근되는 구조, 토큰 원문 DB 저장, 토큰 로그 출력.

## 3. 공통 오류 응답

```json
{ "code": "UNAUTHORIZED", "message": "사람이 읽을 수 있는 설명" }
```

| code | HTTP 후보 | 의미 | 상태 |
| --- | --- | --- | --- |
| VALIDATION_ERROR | 400 | 입력 값 오류 | 미구현 |
| UNAUTHORIZED | 401 | 토큰 없음·형식 오류·미등록 | **구현됨** |
| FORBIDDEN | 403 | 다른 설치의 Ride·평가 접근 | 미구현 |
| CONFLICT | 409 | 상태 충돌, 중복 제출 | 미구현 |
| RATE_LIMITED | 429 | 호출 제한 | 미구현 |
| UPSTREAM_TIMEOUT | 504 | 공공 API 응답 지연 | 미구현 |
| STALE_DATA | 미정 | 원천 데이터가 오래됨 | 미정 — 전체 오류인지 일부 기능 축소인지 MIN-40에서 결정 |
| VEHICLE_UNCERTAIN | 미정 | 차량을 확정할 수 없음 | 미정 — 위와 동일 |

## 4. API 목록 (경로는 후보)

01 문서 C절의 주요 API를 경로 후보로 옮긴 것입니다. 응답 필드는 정하지 않았습니다.

| 기능 | 메서드·경로 후보 | 관련 이슈 |
| --- | --- | --- |
| 익명 설치 등록 | `POST /api/v1/installations` | MIN-40 |
| 정류장 검색 / 근처 조회 | `GET /api/v1/stops?query=` / `GET /api/v1/stops/nearby?lat=&lng=` | MIN-45 |
| 정류장별 도착·후보 버스 | `GET /api/v1/stops/{stopId}/arrivals` | MIN-45 |
| 노선 경유 정류장 | `GET /api/v1/routes/{routeId}/stops` | MIN-45 |
| 차량 평가 요약 / 상세 | `GET /api/v1/vehicles/{vehicleId}/rating-summary` / `.../ratings` | MIN-53 |
| Ride 선택 | `POST /api/v1/rides` | MIN-49 |
| Ride 조회 | `GET /api/v1/rides/{rideId}` | MIN-49 |
| 탑승 확인 | `POST /api/v1/rides/{rideId}/board` | MIN-49 |
| 종료 / 취소 | `POST /api/v1/rides/{rideId}/complete` / `.../cancel` | MIN-49 |
| 목적지 변경 | `PATCH /api/v1/rides/{rideId}/destination` | MIN-49 |
| 평가 제출 | `POST /api/v1/rides/{rideId}/rating` | MIN-53 |
| 푸시 토큰 등록 | `PUT /api/v1/installations/me/push-token` | MIN-47 |

공통 응답 필드(01 문서 기준): `sourceMode`(LIVE/DEMO), `observedAt`(원천 시각이 있을 때만), `fetchedAt`, `freshnessState`, 차량 확인 상태. 원천 시각이 없으면 수신 시각을 관측 시각처럼 채우지 않습니다.

## 5. 환경변수

[`backend/.env.example`](../.env.example) 참고. 현재 실제로 읽는 값은 `SERVER_PORT`뿐이며, 나머지는 이름 후보입니다.

## 6. 미확정 · Data(현준)에게 확인할 질문

- 도착 정보 응답에 차량을 구분하는 식별자가 있는가, 같은 노선 복수 차량을 구분할 수 있는가 → MIN-37 / MIN-39
- 원천 데이터에 관측 시각 필드가 있는가, 갱신 간격·호출 제한은 얼마인가 → MIN-43
- 노선 방향·순환 노선·같은 정류장 중복 경유를 어떻게 표현하는가 → MIN-44
- 지원할 노선 1~2개 후보 → 10/08 Data 판정

## 7. MIN-40/MIN-49로 넘기는 인증 작업

- [ ] `POST /api/v1/installations` 구현과 인증 예외 경로 등록
- [ ] 토큰 해시 저장 테이블과 `InstallationTokenVerifier` 실제 구현으로 교체
- [ ] Ride·평가 소유권 검사(다른 설치 → 403 또는 404 결정)
- [ ] 설치 등록 남용 방지(호출 제한) 필요 여부
- [ ] 앱 재설치로 토큰을 잃었을 때 처리 방침
