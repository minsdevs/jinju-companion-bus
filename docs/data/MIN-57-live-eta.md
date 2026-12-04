# 실시간 도착 시간 매핑

진주시 도착 API의 `resdlTime`과 `timestamp`를 서버의 도착 예정 시간(`etaSeconds`)과 관측 시각(`observedAt`)으로 연결한 근거입니다. 12/4 최종 시연 빌드에 적용했습니다.

## 실측 (2026-12-03 23:27~23:29, 정류소 2118)

같은 정류소를 60초 간격으로 세 번 조회했습니다.

| 조회 시각 | `timestamp` | 120번 `resdlTime` / 남은 정류소 | 151-1 | 350 |
| --- | --- | --- | --- | --- |
| 23:27:31 | 20261203232731 | 215 / 5 | 583 | 122 |
| 23:28:31 | 20261203232831 | 116 / 3 | 583 | 46 |
| 23:29:31 | 20261203232931 | 72 / 2 | 539 | 통과 |

- `resdlTime`은 60초가 지날 때 비슷한 폭으로 줄고, 남은 정류소 5 → 3 → 2와 함께 움직입니다. 초 단위 남은 시간입니다.
- `timestamp`는 조회 시각(KST)과 초 단위까지 같습니다.

## 매핑

| 원천 값 | 서버 값 |
| --- | --- |
| `resdlTime` | `etaSeconds` (초) |
| `timestamp` | `observedAt` (KST) |
| 신선도 | `jinjubus.data.stale-after=PT1M` 안이면 FRESH |

## 확인

- API 응답: `meta.freshnessState=FRESH`, `observedAt`이 현재 시각, `etaSeconds`에 원천 값(80·106·172초 등)
- 앱(Android 에뮬레이터): 도착 카드에 `도착 예정 2분`과 `곧 도착` 표시
- 테스트: [JinjuArrivalClientTest](../../backend/src/test/java/io/github/minsdevs/jinjubus/transit/JinjuArrivalClientTest.java)에서 매핑을, [LiveSourceApiTests](../../backend/src/test/java/io/github/minsdevs/jinjubus/transit/LiveSourceApiTests.java)에서 LIVE API 응답의 `observedAt`·`etaSeconds`를 검사합니다.
