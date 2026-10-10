# MIN-37 · 공식 API 확인

실제 작업자: 현준 / Part: data / 조사일: 2026-10-07 (Asia/Seoul).

현재 종합 판정: **검증 전**. 실제 키로 공식 4서비스의 정상 응답을 확보했다. 정적 노선/정류소 조회와 차량번호 존재는 확인했으나, 차량별 도착 매칭·GPS·갱신 주기·공개 평가 자격·팀원 재확인은 미검증이다. MIN-39/43의 데이터 가능성 관문 통과를 뜻하지 않는다.

## 추가 확인과 현재 인계 상태

- `validation-empty-search.json`: cityCode=38030, routeNo=999999999 검색에서 정상 코드와 빈 목록/totalCount=0을 실제 확인했다. 이전 문자값 검색의 04는 빈 목록의 근거로 쓰지 않는다.
- `validation-auth-execution-note.json`: 프로세스 환경변수에 의도적인 무효 키를 넣은 도시코드 요청 1회가 HTTP 403으로 종료했다. 실제 키 파일은 변경하지 않았다. HTTP 오류 본문은 저장하지 않았으므로 특정 인증 사유 코드나 모든 권한 실패 동작을 확정하지 않는다. 이 파일은 API 응답이 아닌 실행 기록이다.
- 위 추가 2회는 원래 프로필/재검증 5회와 분리했다. 원본 API 응답 21개와 인증 실패 실행 기록 1개를 보존한다. 정상 조회 실패·의도적 입력/인증 실패를 합쳐 가용성으로 해석하지 않는다.
- JSON 요청에 XML gateway 오류가 오는 경우도 수집 도구가 키 제거 후 실패로 저장하도록 보완했다. 이번 실제 무효 키 시험은 HTTP403이므로 XML 저장 분기는 오프라인 시험 근거만 있다.
- 최신 로컬 시험은 10개 통과(기존 8개 + XML 오류 키 제거/실패 저장 + 미지 본문 저장 방지). 기존 '8개' 기록은 최초 검증 시점의 결과다.
- MIN-37에서 노선/정류소/도착/위치·빈 정상 응답·잘못된 입력·통신/인증 실패의 근거를 확보했다. 계정 승인·활용기간·표시된 일일 한도는 아래에서 추가 확인했다. 원천 시각·GPS·매칭·갱신/한도 동작 실측은 후속 검증 범위다. 팀원 원본 대비 재확인과 GitHub 반영 전에는 Done 처리하지 않는다.
- 작업 브랜치는 `data/MIN-37-official-api-check`다. 최신 커밋·PR·main 반영 여부는 Linear MIN-37 기록과 GitHub 이력을 확인한다. 팀원 재확인이 남아 있어 이 문서만으로 완료 처리하지 않는다.

## 계정 승인·활용기간·일일 한도 확인

2026-10-07 Asia/Seoul, 현준이 로그인한 공공데이터포털의 **마이페이지 → 활용신청 현황 → 각 API 상세**를 읽기 전용으로 확인했다. 공개 소개 페이지의 신청 가능량과 구분한 계정 상세의 표시값이다.

| TAGO 서비스 | 계정 / 처리상태 | 활용기간 | 상세기능별 일일 트래픽 |
| --- | --- | --- | --- |
| 버스노선정보 | 개발계정 / 승인 | 2026-10-07 ~ 2028-10-07 | 10,000 |
| 버스정류소정보 | 개발계정 / 승인 | 2026-10-07 ~ 2028-10-07 | 10,000 |
| 버스위치정보 | 개발계정 / 승인 | 2026-10-07 ~ 2028-10-07 | 10,000 |
| 버스도착정보 | 개발계정 / 승인 | 2026-10-07 ~ 2028-10-07 | 10,000 |

노선의 getRouteInfoIem/getRouteNoList/getRouteAcctoThrghSttnList/getCtyCodeList, 정류소의 getCrdntPrxmtSttnList/getSttnNoList/getSttnThrghRouteList/getCtyCodeList, 위치의 getRouteAcctoBusLcList/getRouteAcctoSpcifySttnAccesBusLcInfo/getCtyCodeList, 도착의 getSttnAcctoArvlPrearngeInfoList/getSttnAcctoSpcifyRouteBusArvlPrearngeInfoList/getCtyCodeList 각각의 행에 일일 트래픽 10,000이 표시됐다. 이를 합산해 서비스 전체 호출 예산으로 사용하지 않는다.

확인한 상세 화면에는 당일 사용량·잔여량·한도 초기화 시각이 표시되지 않았다. 상세기능 간 한도 공유 여부와 실제 차단/초기화 동작은 실측하지 않았다. 신청 변경·운영계정 신청·키 변경·추가 API 호출은 수행하지 않았다. 인증키·계정 식별자·연락처·인증키가 보이는 화면 캡처는 근거 파일에 남기지 않는다.

현재 승인과 유효기간은 확인됐지만, 이 화면으로 과거 요청 당시의 권한 상태나 04/99의 원인을 확정하지 않는다. MIN-43에는 표시된 한도와 잔여량/집계 동작 미확인을 함께 전달한다.

## 16:46 재검증 · 요청 오류 가능성

2026-10-07 16:46:32~16:46:35 Asia/Seoul에 정상 조회 5회 추가 실행, 모두 정상 응답. 기존 15개 fixture는 보존했다. 새 자료는 `data/fixtures/recheck-*.json`, 비교 코드는 `data/recheck_request_audit.py`, [비교 결과](MIN-37-recheck.json)에 있다.

| 이전 실패 요청 | 재검증 | 요청 비교 |
| --- | --- | --- |
| JJB381103019 도착: 04 HTTP_ERROR | 정상, 도착 3행 | endpoint와 키 제외 모든 파라미터 동일 |
| JJB999000083 도착: 99 가용한 세션 없음 | 정상, 도착 21행 | endpoint와 키 제외 모든 파라미터 동일 |

공식 도착정보 명세와 endpoint, cityCode/nodeId 대소문자, pageNo/numOfRows/_type를 대조했다. 정류소 ID는 실제 노선 경유정류소 응답에 있고 cityCode=38030도 실제 도시코드 조회와 일치한다. 도구는 디코딩 키를 urlencode로 한 번 인코딩하며 같은 도구로 정상 호출했다. 키 자체는 기록하지 않아 이전/현재 키 바이트 동일성을 증명하는 비교 자료는 없다.

**정정:** 최초 오류 4건 중 2건은 일부러 잘못된 routeId/없는 routeNo를 넣은 입력 시험이었다. 정상 조회와 합쳐 장애율로 해석하면 안 된다. 정상 조회는 최초 13건 중 11건 정상/2건 오류, 별도 입력 시험 2건은 모두 오류다. 이번 재검증 정상 조회는 5건 모두 정상이며 작은 묶음의 결과일 뿐 가용성 추정치가 아니다.

04는 API 본문의 오류코드이며 HTTP 상태코드 4xx 자체를 뜻하지 않는다. 공식 안내는 요청 문제와 기관 API 응답 처리 실패를 모두 가능한 원인으로 든다. 같은 endpoint/파라미터 재호출이 정상인 점에서 이 두 정상 조회 실패의 원인을 **항상 잘못된 요청 형식/ID**로 볼 근거는 약해졌다. 99 메시지도 일시적 원천 세션 부족과 부합하지만 운영자 로그 없이 확정하지 않는다. 입력 시험의 04가 잘못된 입력 때문인지 일시적 원천 오류 때문인지 역시 확정하지 않았다.

120번 위치→도착→위치는 첫 요청 시작부터 마지막 수신까지 약 0.84초다. 위치 앞뒤 6행은 동일, 도착 22행 중 해당 routeId 1행. 따라서 이전 35.79초 수집 간격 문제는 이번 묶음에서 줄였다. 그래도 위치 GPS·원천 시각과 도착 차량번호는 여전히 없고, API 내부 캐시/갱신 차이는 알 수 없다. 짧은 호출 간격만으로 차량 연결을 확정하지 않는다. 이번 작업은 MIN-37의 요청/필드 재검증이며 MIN-39의 매칭 성공 검증이 아니다.

## 실제 수집 결과

2026-10-07 16:36~16:40 Asia/Seoul에 15회 요청, 정상 11회/API 오류 4회. 별도로 샌드박스 안에서 도시코드 조회 1회가 네트워크 오류로 종료했고 파일은 생성하지 않았다. 이 건수는 작은 확인 묶음이며 서비스 가용성 추정치가 아니다. 키는 저장/출력한 URL에 포함하지 않았다.

키 제거 응답은 `data/fixtures/min37-*.json`, 수집시각·행 수·자료형·누락·중복·대조 결과는 [프로필](MIN-37-profile.json)에 있다. `data/profile_fixtures.py`로 키 없이 재계산하고 `data/MIN-37-inspect.ipynb`에서 같은 코드를 확인한다.

| 실제 조회 | 결과 | 근거 파일(접두어 min37-) |
| --- | --- | --- |
| 도시코드 | 138개 중 진주시 citycode=38030 | cities.json |
| routeNo=1 검색 | totalCount=170 중 첫 페이지 100행. 전체 노선 목록 아님 | routes-query1.json |
| 110번 공영차고지→예상 | routeId=JJB381011010, 정류소 14개, 차량 1대 | route-110-out.json, stops-110-out.json, location-110-out.json |
| 110번 예상→공영차고지 | routeId=JJB381011020, 정류소 15개, 차량 1대 | stops-110-in.json, location-110-in.json |
| 120번 공영차고지→진양호공원 | routeId=JJB381012010, 정류소 46개, 차량 6대 | stops-120-out.json, location-120-out.json |
| 진주시청 JJB381235006 도착 | 20행 중 위 120번 routeId의 도착 1행 포함 | arrival-120-cityhall.json |
| 공개 정류소 좌표 주변 | 5행 중 진주시 4행, citycode=38060 1행. 도시 필터 필요 | nearby-public-stop.json |
| 110번 종점 도착 2회 | 오류 04/HTTP_ERROR와 99/가용한 세션이 존재하지 않음(30/30) | arrival-110-out-terminal.json, arrival-110-in-terminal.json |
| 잘못된 routeId | 04/HTTP_ERROR. 정상 빈 목록으로 해석 금지 | location-invalid-route.json |
| 없는 routeNo 검색 | 04/HTTP_ERROR. 실제 빈 정상 응답 확보 실패 | routes-empty-query.json |

후보는 실제 목록에서 확인한 110번/120번이다. 110번은 양방향 차이를, 120번은 여러 차량과 도착정보를 확인하기 위한 **검증 후보**이며 제품 지원 확정 목록이 아니다. out/in은 수집 묶음의 이름이고 원천 방향 코드가 아니다.

## 실제 필드 사전

JSON 원천 자료형을 보존했다. 이 표는 이번 묶음의 관찰이며 전체 도시 고정 스키마 보장이 아니다.

| 원천 필드 | 실제 자료형/뜻 | 확인과 제한 |
| --- | --- | --- |
| citycode, cityname | int, str / 도시코드·이름 | 진주시 38030. 주변 정류소는 다른 도시도 반환 |
| routeid | str / 원천 노선 ID | 노선/정류소/도착에 존재. 위치 행에는 없어 요청 routeId가 문맥 |
| nodeid | str / 원천 정류소 ID | 정류소·도착·위치에 존재. 이름만으로 합치지 않음 |
| nodeno | str 또는 int / 표시 정류소 번호 | 02088 같은 선행 0 보존. nodeid와 구분 |
| routeno | int 또는 str / 표시 노선번호 | 300-1 같은 값 존재. routeid 대신 식별키로 사용 금지 |
| routenm | int / 위치 응답의 노선번호 | 관측 8행 모두 int. 문자열만 온다고 가정 금지 |
| vehicleno | str / 차량번호 | 위치 8행 모두 존재. 도착 20행에는 필드 자체가 없음 |
| nodeord | int / 해당 노선 정류소 순서 | 위치 8행, 노선 정류소 75행에서 확인. 통과시점의 세부 의미 미확인 |
| gpslati, gpslong | float / 정류소 WGS84 좌표 | 정류소에 존재, 위치 8행에는 없음. 차량 GPS로 대체 금지 |
| arrtime | int / 도착 예상 초(공식 명세) | 도착 20행에 존재. 실제 도착 오차 미측정 |
| arrprevstationcnt | int / 남은 정류소 수(공식 명세) | 도착 20행에 존재. 순서 차이로 차량 정답 확정 금지 |
| vehicletp | str / 차량 유형 | 차량번호 아님 |
| routetp | str / 노선 유형 | 검색 100행 중 2행 빈 문자열 |
| startvehicletime, endvehicletime | str 또는 int / HHMM(공식 명세) | 첫 0 포함 문자열과 정수 혼재. 운행일 규칙 별도 확인 |
| 방향 코드/이름 | 필드 미관측 | routeId별 기종점/순서를 보조 자료로 전달. 코드 임의 생성 금지 |
| 원천 관측시각 | 필드 미관측 | observedAt 확인 불가. 도구의 requestStartedAt/fetchedAt만 기록 |

## 품질 점검과 지원 제한

- 위치 8/8행은 요청 routeId의 `(nodeid,nodeord)`에 정확히 1개씩 대응하며, 각 응답의 차량번호는 중복되지 않았다. **위치↔노선 정류소 구조 점검**이며 도착↔차량 매칭 정답 검증이 아니다.
- 120번 6대 중 2대는 동일 nodeid=JJB381225009/nodeord=32다. 서로 다른 차량번호이므로 정상 복수 차량일 수 있다. 순서로 중복 제거하거나 하나를 임의 선택하면 안 된다. 심각도 높음, 관찰 신뢰 높음.
- 위치 8/8행에 GPS·원천 시각이 없고 도착 20/20행에 차량번호·원천 시각이 없다. 이 응답만으로 API_AUTO 차량 확정/실측 신선도를 주장할 수 없다. 심각도 높음, 관찰 신뢰 높음. 후속 MIN-39/43/48에서 확인한다.
- 120번 위치 fetchedAt=16:37:30.114921, 도착 fetchedAt=16:38:05.905313으로 약 35.79초 차이다. 동시 관측이 아니며 원천 지연은 알 수 없다. 임계값은 이 작업에서 정하지 않는다.
- routeNo=1 검색 첫 100행은 totalCount=170보다 작다. 전체 도시 지원으로 일반화 금지. 전체 seed는 MIN-44 범위다.
- 최초에는 실제 정상 빈값 응답이 없었으나 추가 숫자 노선 검색에서 정상 빈 응답을 확보했다(추가 확인 절). 빈 응답이 실제 노선 운행 중 무도착 상황도 대표한다고 일반화하지 않는다.
- 오류 04/99의 원인은 확정하지 않았다. 성공/실패 모두 보존한다. 무효 키 인증 실패 HTTP403은 추가 확인했지만 특정 권한 사유나 만료/미신청 상태는 미검증이다.
- 1개 시간대의 소량 자료로 시계열 변화·갱신 간격·호출 잔여량·실차 정답·도시 전체 정확도를 판단할 수 없다.

허용: 정적 노선·정류소 재생과 검증 후보 확인. 금지: ETA를 임의 차량번호와 결합한 점수 공개, 차량 GPS가 있다고 가정한 탑승 확정, 수집시각을 원천 관측시각으로 표시. 차량 매칭 확인 전에는 DEMO/정적 기능과 불확실 상태를 구분한다.

## 공식 출처

- 노선: https://www.data.go.kr/data/15098529/openapi.do
- 정류소: https://www.data.go.kr/data/15098534/openapi.do
- 도착: https://www.data.go.kr/data/15098530/openapi.do
- 위치: https://www.data.go.kr/data/15098533/openapi.do

네 서비스의 공개 페이지는 무료, 이용허락범위 제한 없음, 개발계정 신청 가능 트래픽 10,000으로 표시한다. 계정 승인·기간·상세기능별 일일 트래픽 표시값은 위 계정 확인 절에 기록했다. 잔여량·집계/초기화 동작은 미확인이다. '실시간' 표기는 측정한 갱신 간격이나 지연 보장이 아니다.

도착 명세에는 routeid/nodeid/arrtime(초)/arrprevstationcnt가 있고, 위치 명세에는 vehicleno/nodeord/nodeid와 선택 좌표가 있다. 공개된 도착 출력 표에는 차량번호, 방향, 원천 관측시각이 없다. 실제 진주 응답의 존재·형식·누락과 직접 차량 연결 가능 여부는 별도로 확인해야 한다. MIN-39의 매칭 성공 근거로 문서 표만 사용하지 않는다.

## 로컬 키와 한 번의 호출

Python 3.11 이상, 추가 패키지 없음. 저장소 루트의 Git 제외 파일 `.env`에 `TAGO_SERVICE_KEY=발급받은 디코딩 키`를 사용한다. 키는 채팅·명령 인자·Git에 넣지 않는다. 환경변수 TAGO_SERVICE_KEY가 있으면 파일보다 우선한다.

`python data/tago_probe.py --help`로 호출 종류를 확인한다. `--param NAME=VALUE`를 반복해 필요한 값을 전달하고 `--output data/fixtures/고유한이름.json`을 지정한다.

| 종류 | 필수 파라미터 | 의미 |
| --- | --- | --- |
| cities | 없음 | 공식 도시코드 조회 |
| routes | cityCode, routeNo | 노선번호 검색(첫 페이지만) |
| route-stops | cityCode, routeId | 노선 경유정류소 |
| route | cityCode, routeId | 공식 노선 ID의 기본정보 |
| location | cityCode, routeId | 같은 노선의 차량 위치 |
| arrival | cityCode, nodeId | 정류소 도착정보 |
| nearby-stops | gpsLati, gpsLong | 공개 정류소 주변 좌표 조회 |

좌표는 개인 이동 경로 대신 공개 정류소 좌표를 사용한다. 정상 조회의 도시코드·노선/정류소 ID는 실제 목록에서 사용하고, 오류 시험의 인공 값은 구분한다. 도구는 numOfRows=100으로 1페이지를 요청하지만 도시코드처럼 이 제한을 적용하지 않는 endpoint도 있다. 재시도·반복 수집 및 전체 목록 수집 도구가 아니다. 결과는 원천 구조/자료형을 유지하되 키 이름/문자열을 제거한다. 수집시각은 원천 관측시각이 아니다. HTTP·통신·알 수 없는 형식 오류는 URL/본문을 저장하지 않는다. JSON은 구조를, XML은 키 제거 문자열을 저장하고 responseFormat으로 구분한다. XML 오류는 정상 성공으로 판정하지 않는다. 출력 파일을 덮어쓰지 않는다.

커밋 전 응답의 비밀값·개인정보를 다시 검토한다. 차량번호는 공식 버스 식별 데이터로만 사용하고 개인 탑승 경로와 결합하지 않는다.

## 검증·재현 및 남은 확인

실제 실행은 fixture의 endpoint/parameters로 재현한다. 출력 경로는 매번 새 이름 사용:

```powershell
python -B data/tago_probe.py cities --output data/fixtures/recheck-cities.json
python -B data/tago_probe.py route-stops --param cityCode=38030 --param routeId=JJB381012010 --output data/fixtures/recheck-stops.json
python -B data/tago_probe.py location --param cityCode=38030 --param routeId=JJB381012010 --output data/fixtures/recheck-location.json
python -B data/tago_probe.py arrival --param cityCode=38030 --param nodeId=JJB381235006 --output data/fixtures/recheck-arrival.json
python -B data/profile_fixtures.py
python -B data/recheck_request_audit.py
python -B -m unittest discover -s data -p test_tago_probe.py -v
```

2026-10-07 로컬 8개 시험 통과: 중첩 키 제거, 미지/오류 스키마 실패 판정, 리다이렉트 차단, 키 누락 종료, HTTP/통신 오류 URL 억제, 덮어쓰기 방지, 빈 정상 응답 구조/수집시각 보존, BOM/키 로딩 우선순위. 이 시험은 네트워크 없는 모의 입력이다. 실제 성공·오류 15개 파일과 구분한다. 새 프레임워크/패키지/CI는 추가하지 않았다.

개별 확인 순서: 공식 필드 설명 → fixture 요청/응답/시각 → 프로필과 이 표 대조 → 위치↔정류소 8행 대조. 담당자 검증과 재현 가능한 원본을 완료 근거로 사용하며 다른 팀원 확인은 요구하지 않는다(2026-10-10 민석 결정). 키 제거본만 저장했고 별도 비밀 원본/개인 이동경로는 저장하지 않았다.

MIN-39: 위치 1대/양방향/6대 및 같은 순서 복수 차량·도착 fixture 전달. 동시 관측·정답 근거·매칭 정확도는 후속 검증. MIN-40: 필드 사전과 미관측 observedAt/direction/차량 GPS, 도착 차량번호 부재 전달. MIN-43: 04/99 오류, 원천 시각 미확인, 계정별 승인/기간/상세기능별 일일 트래픽 10,000 표시와 잔여량·집계/초기화 동작 미확인 전달. PR #7은 main에 반영됐고 10/10 AI 오프라인 교차 재현에서 보고서 일치를 확인했다. 산출물 완료와 LIVE·실차 미검증을 구분한다.
