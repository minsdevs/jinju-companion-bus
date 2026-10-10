# MIN-39 · 도착정보와 차량 연결 PoC

실제 작업자: 현준 / data. 확인일: 2026-10-07 (Asia/Seoul).

현재 판정은 **원천 응답 간 식별자 연결 후보 확보 / 실제 차량·탑승 검증 전**이다. 사용자가 추가로 승인한 진주시 API를 조회했다. 120번의 도착 3행은 두 위치 응답에서 각각 같은 차량 식별자 1개와 연결된다. 그중 도착 조회가 위치 조회 사이에 들어간 사례는 2개다. 실제 차량 관찰·독립 정답·민석 재현·main 반영은 남았다. MIN-39를 완료하거나 차량별 공개 점수에 연결할 근거는 아직 없다.

## 파일과 재현

- `data/jinju_probe.py`: 승인된 진주시 endpoint에 한 번 요청하고 인증키를 제거해 저장한다. 재시도·주기 수집은 없다. 기존 `tago_probe.py`의 키 로드·인코딩·비밀값 제거·리다이렉트 차단을 재사용한다.
- `data/arrival_match_poc.py`: TAGO/진주시 정규화와 후보 비교. 실제 차량 확정 함수가 아니다.
- `data/min39_cases.py`: 원본 파일 → 정규화 → 후보/제외 이유 → 판정을 재현한다.
- [고정 사례 결과](MIN-39-cases.json): 원본 텍스트의 UTF-8/LF 정규화 SHA-256, 파일명, 후보, 누락, 시간 차이를 포함한다. Git의 Windows 줄바꿈 변환에도 재현할 수 있으며, HTTP 전송 바이트의 해시는 아니다. 호출 없이 재계산할 수 있다.
- `data/fixtures/min39-jinju-*.json`: 정상 응답 12개와 HTTP 오류 요약 1개. MIN-37의 TAGO 원본도 재사용한다.

저장소 루트에서 Python 표준 라이브러리만 사용한다.

```powershell
python -B -m unittest discover -s data -p 'test_*.py' -v
python -B data/min39_cases.py --output docs/data/MIN-39-cases.json
```

실행 결과: **31개 통과**(매칭 14, 진주시 수집 7, 기존 TAGO 수집 10). 고정 사례 8개, 대상 도착 7행, 위치 한쪽 기준 식별자 후보 3행/노선 후보 4행, 대상 도착 누락 1사례, 독립 정답 0, 탑승 확정 0. 이 비율은 정확도·가용성·진주시 전체 지원률이 아니다.

## 진주시 API 승인과 요청 경로

근거는 [공공데이터포털 경상남도 진주시_버스정보](https://www.data.go.kr/data/15157536/openapi.do)의 공개 명세, 현준이 로그인한 활용신청 상세, 아래 실제 응답이다. 개발계정 승인, 활용기간 2026-10-07~2028-10-07, 상세기능 13개 행 각각 일일 트래픽 10,000 표시를 확인했다. 잔여량·집계 공유·초기화·실제 차단은 미확인이다. 한도를 합산하지 않는다.

공개 Swagger의 Base URL은 `apis.data.go.kr/5310000/`였지만, 승인 상세 EndPoint는 **`https://apis.data.go.kr/5310000/jinjubus`**였다. 전자에 `getRouteList`를 붙인 요청은 HTTP400 / `12 NO_OPENAPI_SERVICE_ERROR`, 후자는 같은 기능 정상 코드 `200`을 반환했다. 따라서 이번 최초 오류는 서비스 경로 누락과 부합한다. 이를 인증키 오류나 과거 TAGO 04/99의 원인으로 일반화하지 않는다.

| 기능 | 정상 조회 경로 / 키 제외 파라미터 |
| --- | --- |
| 노선 | `/jinjubus/getRouteList` |
| 경유정류소 | `/jinjubus/getRouteBsta`, `routeNo`, `suptNo` |
| 위치 | `/jinjubus/getBusLoc`, `routeNo`, `suptNo` |
| 도착 | `/jinjubus/getBstaArrival`, `bstaSrvcId` |

추가 외부 요청은 14회(잘못된 Base URL 2회, 정상 경로 12회)였다. 최초 HTTP400은 파일 없이 종료했고, 두 번째는 알려진 gateway 필드만 요약 저장했다. 별도 샌드박스 네트워크 실패 1회는 응답 파일이 없다. 정상 응답은 17:16~17:17에 수집했다. 키·계정 식별자·키가 보이는 화면은 근거에 포함하지 않았다. 승인이나 설정을 변경하지 않았다.

필요 시 **새 파일명**으로 재조회한다. 요청 횟수는 명령당 1회이며 기존 fixture를 덮어쓰지 않는다. 이 명령은 위 오프라인 재현과 달리 실제 호출량을 사용한다.

```powershell
python -B data/jinju_probe.py location --param routeNo=120 --param suptNo=0 --output data/fixtures/min39-review-location.json
python -B data/jinju_probe.py arrival --param bstaSrvcId=35006 --output data/fixtures/min39-review-arrival.json
```

키는 인자에 넣지 않는다. 선택적 프로세스 환경변수 `JINJU_SERVICE_KEY`, 또는 기존 로컬 `.env`의 디코딩된 `TAGO_SERVICE_KEY`를 사용한다. `.env`는 Git 제외 대상이다. 이번 진주시 정상 호출은 기존 일반 인증키로 실행했다.

## 실제 필드와 계약 인계 초안

| 항목 | TAGO 실제 응답 | 진주시 실제 응답 / 적용 제한 |
| --- | --- | --- |
| 노선 키 | `cityCode + routeId` | `routeNo + suptNo`. 110번은 suptNo=0/1이 다른 경유 계통이므로 routeNo만으로 합치지 않는다. |
| 방향 | 검사한 도착/위치에는 직접 방향 필드 없음. 별도 routeId를 유지 | 도착/위치 `drctNm`, 정류소 `drct`. 둘의 코드 대응은 미확인. 진주시 노선 응답은 양방향 정류소를 포함한다. |
| 차량 | 위치 `vehicleno` 전체 번호판 문자열, 도착에는 없음 | 양쪽 `vhno` 4자리 문자열. 선행 0을 보존한다. 전체 번호판·도시 전체 유일성은 미확인. |
| 정류소 | `nodeid`, `nodeord` | `bstaSrvcId`/`pasgBstaSrvcId` 정수, `sqno`, `drct`. TAGO ID/표시번호와 자동 변환하지 않는다. |
| 위치 좌표 | 검사한 위치 응답에는 없음 | 위치 `lgtd`, `lttd`가 존재. 정밀도·현장 일치 여부는 미검증. |
| 남은 정류소 | `arrprevstationcnt` | `resdlBstaCnt`. 정류소 순서 차이를 차량 정답으로 쓰지 않는다. |
| 잔여시간 | `arrtime`을 초로 보존 | `resdlTime`은 공개 명세에 단위 설명이 없어 raw로 보존, `etaSeconds=null`. |
| 시각 | 위치/도착에 원천 시각 없음 | `timestamp`는 명세상 응답일시. 위치 `altrDtm`은 문자열 원형만 보존; 의미·타임존·갱신 동작 미확인. |

노선 원본 `routeAll`은 207행이다. 110/0 경유정류소는 29행(방향 1:14, 2:15), 120/0은 92행(각 46). `totalCount=1`은 바깥 노선 객체 수이며 정류소 행 수가 아니다. 이 수치는 조회한 응답의 크기이며 운행·서비스 지원을 뜻하지 않는다.

MIN-40에 넘길 키 초안은 **provider + provider 내부 노선 키 + 원형 차량 식별자**다. 예: `JINJU/120/0/5849`. TAGO 번호판 끝 네 자리를 잘라 진주시 `vhno`와 합치지 않는다. 정류소 occurrence는 노선과 방향 내 방문 순서까지 구분한다. TAGO는 `(cityCode, routeId, nodeord, nodeid)`, 진주시는 `(routeNo, suptNo, drct, sqno, bstaSrvcId)`를 보존하는 초안이다. 회차·반복 방문의 의미와 두 API의 방향 대응을 확인하기 전에는 제품 계약으로 확정하지 않는다.

PoC 내부 `sourceJoinState=EXACT_ID_CANDIDATE`는 같은 provider/노선/차량 식별자의 원천 행 연결만 뜻한다. 제품의 `verificationState`와 구분한다. `observedAt=null`, 미확인 `vehicleId=null`, `publicEligible=false`를 유지한다. `altrDtm`이나 수집 `fetchedAt`을 관측시각으로 바꾸지 않는다. 최신 MIN-40의 `freshness=UNKNOWN`과 미확인 차량 공개 제외 원칙에 맞춘 인계이며 API/DB 파일은 수정하지 않았다.

## 실제 8사례

시간 폭은 도착·위치 요청들의 첫 시작부터 마지막 수신까지다. 원천 시각 일치·원천 캐시 갱신을 보증하지 않는다. `EXACT`도 실제 탑승 정답이 아니므로 모두 UNCERTAIN이다.

| 사례 ID | 대상 / 위치 행 | 시간 폭(초) | 원천 결과 / 한계 |
| --- | --- | ---: | --- |
| `tago-110-one-out` | 110 출발 방향 / 1 | 586.006 | 후보 1개, 도착 차량 ID 없음, 큰 시각 차이. 단일 차량이라고 확정하지 않음. |
| `tago-110-one-in` | 110 반대 방향 / 1 | 586.704 | 다른 routeId로 분리, 후보 1개. 정답·동시성 미확인. |
| `tago-120-multiple-including-shared-order` | 120 / 6 | 38.081 | 후보 6개 유지. 같은 nodeord 차량이 있어도 합치거나 ETA 순으로 고르지 않음. |
| `tago-120-short-bracket` | 120 / 6 | 0.837 | 위치→도착→위치. 후보 6개. 짧은 간격만으로 ID 부재를 보완하지 않음. |
| `jinju-120-cityhall-out` | 120/0, 정류소 35006 / 15 | 2.656 | 도착 vhno=5849, 방향명 진양호공원, 두 위치에서 각각 1개 일치. 도착이 위치 조회 사이에 있음. |
| `jinju-120-cityhall-in` | 120/0, 정류소 35005 / 15 | 2.656 | vhno=5447, 방향명 공영차고지, 두 위치에서 각각 1개 일치. 반대 방향 사례, 도착이 위치 조회 사이에 있음. |
| `jinju-120-garage-in` | 120/0, 정류소 2118 / 15 | 4.526 | vhno=5442, 두 위치에서 각각 1개 일치. 도착은 두 번째 위치 요청 직후라 bracket 검증 건수에서 제외. |
| `jinju-110-one-no-arrival` | 110/0, 정류소 2118 / 1 | 2.133 | 위치에는 5844가 있으나 도착 20행 중 110/0 없음. TARGET_ARRIVAL_ABSENT, 차량 추정 생성 안 함. |

8사례는 선택한 고정 샘플이며 독립 표본 8개가 아니다. 여러 사례가 같은 위치·정류소 원본을 공유한다. 대상 도착 누락 1건을 분모에서 제거하지 않는다. 실제 오매칭 횟수와 정확도는 독립 정답이 없어 계산하지 않는다.

오프라인 **합성** 시험은 식별자 불일치, 동일 ETA의 복수 차량, 반대 방향, suptNo/provider 경계, 중복 행, 반복 정류소, 음수 순서 차이/회차, 방향별 순서 분리, 필수 ID 누락, API 오류, 응답시각 오용을 검증한다. 이들은 실제 오류 발생률·실제 회차 관찰의 근거가 아니다. 진주시 빈 정상 응답·의도적 잘못된 파라미터·무효 키 호출은 추가로 실행하지 않았다. 관련 TAGO 실제 시험은 MIN-37 기록이며 진주시에도 동일 동작이라고 주장하지 않는다.

## 후보 판정과 지원 범위

직접 식별자가 있으면 provider·노선 키·차량 ID를 우선 대조하고 양쪽에 있는 방향명이 다르면 제외한다. 식별자가 불일치할 때 ETA/거리로 대체하지 않는다. 직접 식별자가 없으면 노선 후보를 모두 남긴다. ID 없는 단일 차량, 같은 ETA, 중복 행, 정류소 순서 차이는 확정 조건이 아니다. 정류소 occurrence가 여러 개거나 방향 코드가 다르면 순서 차이도 계산하지 않는다. 음수 차이는 회차 미검증으로 남긴다.

지원 후보는 **진주시 120/0의 제한된 원천 행 연결 실험**이다. 110/0은 위치/정적 조회 후보지만 이번 목표 정류소 도착이 없어 연결 지원을 확인하지 못했다. TAGO 110/120도 정적·후보 정보만 가능하다. 다른 노선, 시간대, 공급자 간 교차 매핑, 동일 vhno 재사용, 회차, GPS 정확도, 실시간 안내는 미확인이다.

MIN-40/49 및 Mobile에 넘길 적용 조건:

- 실연동·차량별 점수 결합은 아직 차단한다. 검증 전 허용 범위는 Mock/정적 기능이다. 원천 후보 정보는 검증용 도구에서만 `미확인`으로 구분한다.
- 제품에 CONFIRMED/API_AUTO, 탑승 차량 확정, 검증된 최신 위치, 초 단위 ETA, 차량별 공개 점수·실시간 알림을 표시하지 않는다.
- 최소 추가 근거는 독립 차량 확인, provider 내부 식별자 유일성/수명, 방향·occurrence 대응, 원천 시각·최신성 규칙, 누락/복수 후보 처리와 계약 합의다. 직접 ID 일치만으로 이 조건을 대체하지 않는다.

## 민석 재현과 다음 검증

민석은 같은 branch/commit의 파일을 받아 위 두 명령을 실행한 뒤 다음 원본 3사례를 직접 대조한다. 키나 추가 호출은 필요 없다. 원본-결과 SHA-256을 함께 확인한다.

1. 한 대/누락: `min39-jinju-110-bracket-before.json` + `min39-jinju-arrival-2118.json` + after. 110/0 도착 부재가 새 차량 확정으로 바뀌지 않는지 확인한다.
2. 복수 차량: `min39-jinju-120-bracket-before.json` + `min39-jinju-arrival-35006.json` + after. 15대 중 routeNo/suptNo/vhno/drctNm이 일치하는 후보 5849만 남되 UNCERTAIN인지 확인한다.
3. 반대 방향: 같은 위치 원본 + `min39-jinju-arrival-35005.json`. 5447/공영차고지와 위 5849/진양호공원이 섞이지 않는지 확인한다.

기대 상태는 정확한 **원천 ID 후보**, **불확실**, **도착 누락**의 재현이며 실제 차량 정답 성공을 주장하지 않는다. 민석 재현은 아직 미실행이다. 현장 번호판/탑승 관찰은 별도의 실제 근거가 필요하고 현재 0건이다.

MIN-43에는 `altrDtm`/응답 timestamp/수집시각의 구분, 잔여시간 단위, 반복 수집에서 실제 갱신·누락·한도 확인을 넘긴다. MIN-49에는 미확인 후보를 탑승·평가 확정으로 승격하지 않는 조건을 넘긴다. MIN-56 현장 검증 시 독립 정답을 별도로 확보한다. 해당 Part 코드는 변경하지 않았다.

작업 branch: `data/MIN-39-arrival-vehicle-poc`. 최신 main `3d00ae6`에서 시작해 아직 main에 없는 MIN-37의 수집기/원본을 보존했다. MIN-37의 draft PR #7이 선행이며, MIN-39의 main 대상 PR에는 선행 커밋도 포함된다. 이 문서와 로컬 시험만으로 두 이슈를 Done 처리하지 않는다. 정확한 커밋·PR·인계 상태는 Linear MIN-39와 GitHub 변경 이력에 기록한다.
