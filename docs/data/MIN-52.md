# MIN-52 · 차량 후보·정류장 진행 계산과 실패 재생

현준/data · 2026-10-15 Asia/Seoul · 현준 요청의 Codex AI 실행

**오프라인 계산·실패 재생 범위의 검증을 완료했다. LIVE 차량 확인과 운영 임계값은 미검증이다.** 최신 main `2cf4cb7`에서 `data/MIN-52-matching-progress`를 시작했다. MIN-44는 main/Done이며, MIN-48의 GPS 보조·신원 승격 금지·고정 Ride 정책을 입력 제약으로 사용했다. MIN-48의 현장 완료와 MIN-56의 추가 관찰은 유지한다. 오늘 사용자는 추가 탑승이 불가능하다고 답했으며 새 현장 일정은 정하지 않았다.

## 산출물과 재현

| 파일 | 용도 |
| --- | --- |
| [progress_poc.py](../../data/progress_poc.py) | 기존 MIN-39/44 정규화를 재사용한 후보·occurrence·진행 검사. 네트워크/서버/휴대폰 접근 없음 |
| [progress_cases.py](../../data/progress_cases.py) | 저장 공개 원본 재생과 명시적 합성 정상·실패 입력/기대값 생성 |
| [min52-synthetic.json](../../data/fixtures/min52-synthetic.json) | 공통 DEMO seed와 37개 합성 입력/기대값. 현재 GPS나 실제 API 응답이 아님 |
| [MIN-52-results.json](MIN-52-results.json) | 같은 결과 형식의 실제 원본 재생 4개·합성 37개, 공개 원본 해시·미확인 정책 |
| [test_progress_poc.py](../../data/test_progress_poc.py) | 잘못된 방향·음수·후보 임의 선택·ID 변경·시간/입력·재현성 검사 |

Python3.11.9 표준 라이브러리만 사용한다. 추가 패키지·공공 API 호출·기기 위치 수집·DB/API 변경·CI 추가는 없다. 저장소 루트에서 실행한다.

```powershell
python -B data/progress_cases.py
python -B -m unittest discover -s data -p 'test_*.py'
```

첫 명령은 합성 fixture와 보고서를 재생성한다. 고정 fixture의 한 사례를 별도로 재생하려면 다음처럼 공통 seed를 합친다.

```powershell
@'
import json, sys
sys.path.insert(0, 'data')
from progress_poc import evaluate
f = json.load(open('data/fixtures/min52-synthetic.json', encoding='utf-8'))
c = next(x for x in f['cases'] if x['id'] == 'selected-vehicle-disappears')
print(json.dumps(evaluate(seed=f['sharedSeed'], **c['input']), ensure_ascii=False, indent=2))
'@ | python -B -
```

기대 결과는 HOLD·UNMATCHED이며 selectedVehicleNo는 원래 DEMO-BUS-A다. 다른 버스가 보인다고 바꾸지 않는다. nextCursor는 기존 승인된 DEMO cursor를 유지한다.

## 후보와 정류장 계산 규칙

1. `(provider, sourceMode, routeSourceId)`를 먼저 구분한다. 원천 키는 MIN-44의 `JINJU:route:<routeNo>:<suptNo>`·`JINJU:stop:<id>`를 재사용한다. Backend의 DB UUID나 같은 이름/다른 공급자 ID와 합치지 않는다.
2. 목적지는 선택한 노선·방향에서 승차 occurrence보다 뒤에 있는 명시적 sequence여야 한다. 정류장명이나 stopId만으로 같은 정류장의 첫/다음 방문을 임의 선택하지 않는다. 다른 방향의 sequence를 빼거나 회차 때 0으로 되감지 않는다.
3. 선택 차량이 없으면 후보를 보여줄 수 있어도 자동 선택하지 않는다. 이미 선택한 차량은 정확한 원천 ID로만 찾으며, 같은 ID 중복·소실·복수 미선택 후보는 보류한다. rideId·선택 차량을 바꾸지 않고 공개평가 자격은 항상 false다.
4. 원천 통과 정류장 ID와 명시적 sequence(있을 때)가 선택 방향의 occurrence 하나에 대응해야 한다. `drctNm` 이름을 `drct=1/2`로 추측하지 않는다. Jinju 어댑터는 검증되지 않은 directionCode와 observedAt을 null로 둔다.
5. 같은 방향의 정적 sequence에서 `목적지 sequence - 원천 occurrence sequence`를 **remainingStopsDiagnostic**으로 계산한다. 이 값은 `pasgBstaSrvcId`의 원천 지시점 기준 산술이며 실제 버스가 지금 정차한 정류장·실시간 남은 정류장·resdlBstaCnt·ETA로 검증된 값이 아니다. 방향이 명백히 다르거나 목적지를 지나면 숫자를 내지 않고, 음수·절댓값·0으로 강제 보정하지 않는다.
6. source/receipt 시각을 분리한다. 관측시각 없음·미래/역순/중복·오래된 값·점프·좌표 누락·통신 불가에서 보류한다. 더 최신 관측시각을 가진 같은 좌표/같은 occurrence는 합성 정상 정차이며 좌표가 같다는 이유만으로 stale이라고 하지 않는다.
7. 이 도구의 정상은 **DEMO_PROGRESS_OK**이며 차량 신원 CONFIRMED가 아니다. 목적지 도달/통과로 Ride 종료·평가·알림 발송을 실행하지 않는다. HOLD의 진단 숫자는 참고값이고 `progressUsableForDemo=false`면 적용하지 않는다. REJECT_INPUT에는 새 cursor가 없으며 호출자는 기존 상태를 변경하지 않는다.

입력은 `seed/context/snapshot/now/previous/policy`이며 HTTP DTO가 아닌 Data 검증 형식이다. snapshot rows는 공개 버스 좌표만 받는다. 이전 cursor의 임의 metadata는 출력하지 않는다. 최대500행은 도구 입력 상한이며 운영 지원 차량 수/수집 권고가 아니다.

## 실제 공개 원본과 합성 결과

새 API 요청은 0회다. 기존 10/07 공개 위치 원본3파일·정적 원본3파일을 재사용하며 UTF-8 LF SHA-256을 보고서에 기록했다. 당시 fetchedAt을 재생 clock으로 사용했으며 현재 위치/현재 최신성을 주장하지 않는다.

| 저장 원천 재생 | 선택한 진단 context | 정적 산술 | 판정 |
| --- | --- | --- | --- |
| 110/0 위치 | 원천5844·정적 방향2·목적지15 | 15-15=0 | HOLD |
| 120/0 앞 응답 | 원천5443·정적 방향2·목적지46 | 46-28=18 | HOLD |
| 120/0 뒤 응답 | 동일 원천5443·정적 방향2·목적지46 | 46-28=18 | HOLD |
| 120/0 앞 응답 | 원천5849·정적 방향1·목적지45 | 45-13=32 | HOLD |

위 선택은 공개 source record와 정적 occurrence를 대조하기 위한 명시적 진단 context이며 실제 이용자 선택/독립 차량 정답이 아니다. 방향2/1이라는 정적 계산 범위가 있어도 원천 drctNm 전체 대응과 observedAt은 미확인이어서 LIVE 진행을 허용하지 않았다. 재생4개를 실제 탑승4회·검증 가능한 실차 매칭4건으로 합산하지 않는다.

합성37개 결과는 **DEMO_PROGRESS_OK4 / HOLD28 / REJECT_INPUT5**다. 정상 전진·도착·최신 정차·선택된 차량과 다른 차량 공존은 계산/ID 보존을 확인한다. 회차·반대 방향·역행·같은 stopId 재등장/occurrence 불명·공간/순서 점프·차량 소실·복수 후보·원천 ID 중복·오래된/미래/중복/역순 시각·원천시각/좌표 누락·목적지 통과·노선/공급자/모드 혼합·통신 단절/timeout·잘못된 입력을 별도로 재생했다.

합성 policy의30초·1000m·2sequence는 분기 시험용 숫자다. 수용 가능한 운영 지연·속도·거리/연속 샘플 수를 측정한 것이 아니다. 숫자 policy는 DEMO에서만 허용하고 LIVE에 적용하면 거부한다. 운영 나이·점프 policy는 모두 null/UNVERIFIED, G1은 FAIL_FOR_LIVE다.

## 실제 검사와 인계

**Data69개 unittest 통과**: main의61개 + MIN-52의8개. 정상·실패37기대값, 실제 원본4개의 정적 산술과 HOLD, 잘못된 방향·음수 출력 금지·모호 후보 자동 확정 금지·입력/Ride/차량 불변, TTL 경계, 좌표/시각/정책 입력 거부, metadata 미출력, 두 개별 프로세스의 fixture/report byte 동일을 확인했다. 이는 MIN-48 PR25/74검사 및 MIN-56 PR29/70검사와 별도 브랜치의 결과이며 검사 감소/현장 완료를 의미하지 않는다.

MIN-52의 계산 실험·실패 재생·인계 범위는 위 증거로 검증했다. PR main 반영과 Linear 상태/인계 결과는 해당 PR·이슈에 기록한다. 다른 팀원 승인/회신은 요구하지 않는다.

- **민석/backend MIN-57:** 원천→검증 입력→기대 결과·reason code·fixed ID/occurrence 규칙을 운영 구현에 참고한다. 실제 direction mapping·원천시각/차량 ID 유일성·운영 정책은 별도 검증하며 이 숫자를 운영 설정에 복사하지 않는다.
- **희원/mobile MIN-50/55:** HOLD는 ‘진행 정보 확인 중’, 차량 누락은 ‘선택한 차량 정보를 찾을 수 없음’, 명백한 방향 불일치는 ‘방향 확인 필요’ 같은 안내 후보로 넘긴다. 현재 앱에 적용했다는 뜻은 아니다. 진단 숫자·GPS로 Ride/평가 대상을 바꾸지 않는다.
- **현준/data MIN-63:** 원본 해시·fixture·재현 명령·산술/실차 구분·미지원 조건을 종합 인계에 포함한다. [MIN-48 Draft #25](https://github.com/minsdevs/jinju-companion-bus/pull/25)와 [MIN-56 Draft #29](https://github.com/minsdevs/jinju-companion-bus/pull/29)의 현장 미완료 조건을 별도로 보존한다.

미검증은 실제 서버 수집/캐시/매칭/남은 정류장/알림·HTTP·앱/실기기·추가 현장 GPS/복수차량이며 각 기존 이슈의 책임을 유지한다. 130은 별도 현장 관찰 노선이며 이 변경은 기존110/120 seed의 제품 지원을 확대하지 않는다. LIVE 시각/방향 의미가 검증되고 운영 정책 근거가 확보될 때 Backend MIN-57에서 실제 연결을 재검증한다.
