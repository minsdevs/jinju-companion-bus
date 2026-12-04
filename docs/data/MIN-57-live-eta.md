# 진주 도착 원천 ETA·관측 시각 매핑 (2026-12-04 제안)

MIN-57에서 `resdlTime`·`timestamp`를 해석하지 않고 비워 둔 이유는 **공개 명세에 단위·의미 설명이 없어서**였다. 그 상태로 LIVE를 켜면 앱·API가 `freshnessState=UNKNOWN`, `etaSeconds=null`이 되어 도착 시간을 보여 주지 못한다. 이 문서는 실측 근거와 매핑 제안을 남긴다. **백엔드 담당 확인 전에는 기본 동작을 바꾸지 않는다.**

## 실측 (2026-12-03 23:27~23:29 KST, 정류소 2118)

같은 정류소를 60초 간격으로 3회 조회했다(공공 API 3회).

| 조회 시각 | `timestamp` | 120번 `resdlTime` / 남은 정류소 | 151-1 | 350 |
| --- | --- | --- | --- | --- |
| 23:27:31 | 20261203232731 | **215** / 5 | 583 | 122 |
| 23:28:31 | 20261203232831 | **116** / 3 | 583 | 46 |
| 23:29:31 | 20261203232931 | **72** / 2 | 539 | (통과) |

- `resdlTime` 감소 폭이 경과 60초와 같은 자릿수(−99, −44)이고, 남은 정류소 5→3→2와 함께 줄어 **초 단위 잔여 시간**과 일치한다. 분 단위라면 215분(3시간 35분)이 되어 정류소 5개 앞이라는 관측과 모순된다.
- `timestamp`는 조회 시각의 KST 값과 초 단위까지 일치한다(응답일시).

## 제안 매핑

| 원천 | 현재 | 제안 | 근거·한계 |
| --- | --- | --- | --- |
| `resdlTime` | `etaSeconds=null` | `etaSeconds=resdlTime` (초) | 위 실측 3회. 공식 명세에 단위 표기는 없음 |
| `timestamp` | `observedAt=null` → UNKNOWN | `observedAt=timestamp` (KST) | 응답일시이며 **원천 관측 시각이 아님**. 원천이 캐시된 값을 주면 실제보다 최신으로 보일 수 있음 |
| freshness | 항상 UNKNOWN | `jinjubus.data.stale-after`를 짧게(예: `PT1M`) 설정했을 때만 FRESH | 값 결정은 MIN-43 소관. 설정이 없으면 지금처럼 UNKNOWN |

## 적용 결과 (로컬 검증)

- 저장된 실제 응답 재생 + 로컬 stub(같은 payload, `timestamp`만 현재 시각으로 교체)으로 확인:
  - API: `meta.freshnessState=FRESH`, `observedAt` 현재 시각, `etaSeconds` 원천 값(80·106·172 등)
  - 앱(API35 에뮬레이터): 도착 카드에 `도착 예정 2분`·`곧 도착` 칩 표시, `UNKNOWN` 안내 사라짐
- 단위 테스트: [JinjuArrivalClientTest](../../backend/src/test/java/io/github/minsdevs/jinjubus/transit/JinjuArrivalClientTest.java)에서 `resdlTime`·`timestamp` 매핑을 고정 응답으로 검증, [LiveSourceApiTests](../../backend/src/test/java/io/github/minsdevs/jinjubus/transit/LiveSourceApiTests.java)에서 LIVE API 응답의 `observedAt`·`etaSeconds`를 확인.

## 남는 한계

- 실시간 버스가 없는 시간대(23시 이후)에 측정해 **실제 도착과의 오차**는 확인하지 못했다. 낮 시간대 실차 관찰로 오차를 재야 한다.
- 차량 확정(G1 FAIL_FOR_LIVE)·진행 정보·하차 알림·평가 공개 제외는 이 매핑으로 해결되지 않는다.
- `drctNm`(방향명) ↔ 정적 방향 코드 대응은 여전히 미확인이라 `direction`은 null이고, 정류장별 단일 occurrence 규칙으로만 선택된다.
