# MIN-63 · 10/16 Data 검증 자료 종합 인계

현준/data · 2026-10-16 Asia/Seoul · 현준 요청의 Codex AI 실행

**검증 도구·공개 원본·샘플·계산 규칙·지원 제한을 인계한다.** 최신 MIN-48/56은 양방향2회·GPS12건(차내8)의 Data 분석/보류 판정과 한계를 마감했다. LIVE 자동확정 사용 불가·G1 FAIL_FOR_LIVE·운영값null은 유지한다. 앱 실기기/물리NFC·독립 오차 측정/정확한 병렬 차량 시험은 미실행/미확인이다. 아래 기존1회/6건·315파일·In Progress는 추가 관찰 전 이력이다.

## 10/16 역방향 추가 후 최신 인계

[정방향 JSON](MIN-56-results.json)·[역방향 JSON](MIN-56-reverse-results.json)·[관찰/분석 기록](MIN-56.md)·[GPS/NFC 판정](MIN-48.md)을 확인한다. 최신 시작main은`f26430119e8db53cf35697a160eb9b0cb49cad8d`이며 기존 변경을 보존해origin/main 병합/ancestor 확인 후 작업했다. 다른 Part/API/DB/CI는 변경하지 않았다.

실제 확보는 사용자 전사2세션/12GPS(차내8), 공개 수집290정상응답(위치145/도착145)이다. 역방향 수집은60슬롯/120요청·WINDOW_FINISHED·누락0·재시도0으로 종료했다. 개인 GPS 대조에 사용한 공개 응답은212개(위치106/도착106)·위치행1162이며 역방향은17:40 KST 수신 cutoff로 고정했다. 전체 수집 수와 분석 수를manifest에 따로 기록한다. 상관된 반복 응답/위치점을 독립 매칭으로 세지 않는다.12건HOLD·도구 확정0, 검증된 오연결0이며 오연결률은 미측정이다. 프로젝트30매칭/6앱Ride 목표는 미달/집계 공백을 보존하고 실제 앱Ride 실행0을 인계한다.

사용자가 확인한 개양 도착 순서와 도로 앞뒤 배치는130(번호판 미확인)→13?(번호판 미확인)→탑승130자5444다. 앞 번호판/13?의 정확한 노선을API로 채우지 않았다.390/5585의 노선/말미는 도착 원본에도 있으나 상대 위치/전체 신원은 미검증이다. 비동시 원천점 차이 최대405.124m와 도착 후보 소실을 실패/보류 자료로 넘긴다. 독립GPS오차·source observedAt/accuracy·동일말미 유일성은 미확인, 공개자격false다.

Codex AI의 **Data111개 unittest 통과**, 두 세션 분석 반복 동일·공개120응답 구조/파라미터/응답코드 검사PASS를 확인했다. 최신 인계manifest는**438파일 PASS**이며 파일 수를 관찰 수로 세지 않는다. 손상digest·누락목록·G1 주장 변경3개 메모리 사본도 모두 거부했다. 변경 Markdown의로컬링크69개와 JSON/공유 개인정보 제외 검사를 통과했다. 인계 도구는 분석 원본digest/완료된 수집/공개자격·개인경로 미포함을 대조한다. 수집 진행 중·원본 변조·LIVE 자격 승격 거부와 분석/전체수집 수 분리 회귀4개를 추가했다. 개인 입력이 없으면 과거 GPS 거리 전체 재계산은 불가하며 원본 폰 화면 미열람이다. 별도20분 정류장 관찰은 실행하지 않았고 두 탑승과 합산하지 않았다.

민석MIN-57·희원MIN-58/59·석환MIN-68에 동일 버전/fixture/미확인을 인계한다. Data 조사/원천 의문은 기존MIN-66, 최종 전달/백업은MIN-70으로 이어진다. 원천 증거 공백을 추가 개인6회 탑승·앱 전체 통합·다른 팀원 회신 대기 조건으로 만들지 않는다. 운영/실기기 성공을 전제하지 않는 Data 조사 결론과 지원 제한을 함께 전달한다.

이 브랜치는 모든 Data 산출물이 포함된 최신 main `dcd021269edd6e80310052c2fa1ad3d58e36eb37`에서 시작했다. 다른 Part/API/DB/운영 설정·CI는 변경하지 않았다. 수신자의 승인·대조 회신을 기다리는 조건은 없다.

## 먼저 실행할 명령

저장소 루트, Python3.11.9 표준 라이브러리만 필요하다. 아래 기본 명령은 공공 API·개인 GPS·키·DB에 접근하지 않는다.

```powershell
python -B data/handoff_bundle.py
python -B -m unittest discover -s data -p 'test_*.py'
python -B data/seed_static.py
```

첫 명령은 [MIN-63-manifest.json](MIN-63-manifest.json)의 파일 목록·UTF-8 LF SHA-256·고정 근거 metadata를 대조한다. 변경이 있으면 실패하며 source/원본을 자동으로 고치거나 최신이라고 표시하지 않는다. 새 근거를 검토·기록한 후에만 `python -B data/handoff_bundle.py --write`로 명시적으로 manifest를 갱신한다. Git CRLF/LF 차이는 해시에 영향을 주지 않는다. 이 무결성 검사는 원천 최신성·실측 정확도·운영 지원 승인이 아니다.

고정 계산/실패 결과를 재생성하려면 다음을 실행한다. 생성 JSON은 합성/파생 자료이며 과거 원본을 덮어쓰지 않는다.

```powershell
python -B data/gps_cases.py
python -B data/progress_cases.py
python -B data/rating_policy_cases.py
python -B data/handoff_bundle.py
```

현재 버전에서 위3개 generator 결과는 재실행 byte가 동일했다. 정적 seed를 파일로 재생성하거나 원천 시간 분석을 별도 출력하려면 각 아래 이슈의 명령을 따른다. `tago_probe.py`·`jinju_probe.py`·`collect_*`는 실제 API 호출 도구이므로 위 오프라인 재현과 구분한다. 이 인계에서 새 API 요청은0회다.

## 인계 목록과 결과

| 영역 | 읽을 기록·실행 자료 | 현재 검증 범위 / 제한 |
| --- | --- | --- |
| 원천·필드 사전 | [MIN-37](MIN-37.md), 원본 `data/fixtures/`, `profile_fixtures.py`·`recheck_request_audit.py` | 공식 TAGO/Jinju 요청/오류 원본과 필드 확인. 현재 최신 차량 정보 보장 아님 |
| 도착↔차량 후보 | [MIN-39](MIN-39.md), [결과](MIN-39-cases.json), `min39_cases.py` | 원형 provider/route/vehicle ID·시각 bracket 대조. 독립 실차 정확도/도시 전체 ID 유일성 미검증 |
| 시간·호출 예산 | [MIN-43](MIN-43.md), [정책](MIN-43-policy.json), [측정](MIN-43-metrics.json), [호출 시나리오](MIN-43-quota.json) | 수신 간격/지연과 계산 예산. 운영 polling/TTL/timeout/stale 임계값null. 현재 잔여 quota/실제 제한·초기화 미확인 |
| 정적 노선·정류장 | [MIN-44](MIN-44.md), [seed](../../data/seeds/min44/static-seed.json), [SQL](../../data/seeds/min44/upsert-static.sql), [목적지 DEMO](../../data/fixtures/min44-destinations.json) | Jinju110/0·120/0, route2/stop111/occurrence121. 로컬 SQLite 반복 적용/FK 검사. 이 인계는 운영 DB 적용/실시간 차량 연결 성공이 아님 |
| GPS·NFC | [MIN-48](MIN-48.md), [판정](MIN-48-decision.json), [결과](MIN-48-results.json), `gps_crosscheck.py`·`gps_cases.py` | GPS25/NFC9 합성·신원 승격 금지·고정 Ride 재시도. 별도 전사6건 확보; 추가 실제 조건/물리 NFC 미실행 |
| 후보·정류장 계산 | [MIN-52](MIN-52.md), [결과](MIN-52-results.json), `progress_poc.py`·`progress_cases.py` | 저장 공개 원본 재생4개 모두HOLD, 합성37개(정상DEMO4/보류28/입력거부5). 정적 산술은 실제 remainingStops/ETA 인증이 아님 |
| 실제 관찰 부분 근거 | [MIN-56](MIN-56.md), [집계](MIN-56-results.json), `field_observation_audit.py`, [수집 manifest](../../data/fixtures/min56-20261015-evening/manifest.json) | 130번1회 사용자 보고·수정 전사GPS6건/차내4. 위치85+도착85 성공·해시171개. 단일 방향/차량/시간대·원본 폰 화면 미열람 |
| 평가 수식·5건 | [MIN-60](MIN-60.md), [결과](MIN-60-results.json), `rating_policy_poc.py`·`rating_policy_cases.py` | Backend 손계산6개·경계20개. 기존7일/5건/30일/HALF_UP 유지. 실제 공개평가0건·통계 최적/신뢰도 보장 아님 |

공개 API의 정적 좌표·차량 좌표는 원본 근거이고, 합성 fixture는 분기 시험 입력이며, 사용자 전사본의 집계는 별도 관찰 근거다. 서로 합산해서 실제 탑승/매칭 성공 건수를 늘리지 않는다.

## Backend와 Mobile에 넘기는 규칙

- provider/sourceMode/route/vehicle ID를 함께 구분한다. Jinju 내부 원천 키와 DB UUID, 같은 이름·다른ID 정류장, 반대 방향과 같은 정류장의 재방문 occurrence를 합치지 않는다.
- `fetchedAt`은 수신시각이다. Jinju timestamp는 응답시각 원형, altrDtm은 의미/타임존 미검증 원형이며 observedAt으로 승격하지 않는다. `resdlTime`은 단위 미확인이므로 초/ETA로 변환하지 않는다. 버스 accuracy도 미확인이다.
- 정적 drct1/2와 차량 drctNm의 전체 대응은 미확인이다. 명시적으로 선택한 노선·방향의 이후 occurrence에서만 목적지를 계산한다. 모호/소실/점프/회차/지연은 보류하고 가까운 다른 차량으로 Ride/평가 대상을 바꾸지 않는다.
- GPS 근접·동행과 정적 NFC 매핑은 차량 신원 인증이 아니다. G1 FAIL_FOR_LIVE·미확인 차량 공개평가 제외를 유지한다. NFC는P1 선택 조건 조사이며 태그 구매/설치/물리 성공을 요구하거나 주장하지 않았다.
- 공개평가 분자/분모는 같은 노선+차량의LIVE·COMPLETED·CONFIRMED·publicEligible·최근30일 경계 포함 조건을 만족한 평가만이다. 0건 NO_RATINGS,1~4건 INSUFFICIENT/score=null,5건부터 PUBLISHED. 정책 `weighted-halflife7-min5-30d-v1` 유지,14일/단순 평균은 비교용이다.
- 오프라인 GPS는‘기기 추정’이며 평가 재시도와 별개다. 동일 rideId·원래 차량·평가 본문을 보존한다. 다른 본문409/동시쓰기/소유권·앱 실제 큐는 서버·앱에서 실제 검증할 범위다.

130은 사용자가 지정한 관찰 노선이다. 기존110/120 앱·DB seed 지원을130/전체 진주로 확대하지 않았다. Data PoC 입력의 추가 측정시각/방향/accuracy는 Data 검증 형식이며 HTTP DTO 필드를 임의 추가하지 않았다.

## 실제 확보 수와 재현 한계

현장 실행·전사는 현준, 분석·수집·검사는 현준 요청의 Codex AI다. 실제1회 탑승 보고, 수정 전사GPS6건(차내4·승차 전/하차 후2), API170건 성공을 확보했다. 도구의 차량 확정은0건이며 반복 API875행/85응답/6GPS를 독립 매칭875건/85건·6회 탑승으로 세지 않는다. 프로젝트30매칭·6탑승 목표는 미달이다.

개인 GPS 좌표·개별 촬영/승하차 시각의 경로는 Git/Linear/공유 manifest에 저장하지 않았다. 공개 API170파일+정적 원본의 해시·정적 순서·집계는 저장 자료로 대조 가능하다. 사용자 GPS↔원천 거리 전체 재계산은 동의된 개별 입력을 메모리/stdin에 일시 재제공해야 하며 **이 묶음만으로는 불가**하다. 원본 폰 스크린샷도 직접 확인하지 않았다. 재현 가능한 합성 fixture와 공개 원본 검사·재현 불가한 개인 원본 범위를 구분한다.

MIN-48/56의 남은 Data 행동은 다른 시간대/방향·복수차량·큰 오차 조건의 현장 보완이다. 프로젝트 앱의 권한/통신·평가 큐 실제 검사는 기존 Mobile 통합 이슈에 전달한다. 직전10/15 추가 탑승 불가 보고와 새 일정 미정을 보존한다. 추가 관찰 가능한 일정 및 같은 시간대 원천 수집 준비 시 재개한다. 현재 마감일을 바꾸거나 자동 주말 이월하지 않았다. 원천시각/오차/ID 의미는 실제 근거가 확보될 때 재검증하고 미확인을 정상값으로 채우지 않는다.

10/16 인계 후 [MIN-48 휴대폰 상태 기록](MIN-48.md#1016-휴대폰-권한실내-상태-확인)을 보완했다. 현준이 GPSTest에서 권한 있는 위치값/Time 갱신 → 권한 거부 시 GNSS 접근에 권한이 필요하다는 팝업 → 원래 권한 복구 후 재갱신을1회 보고했다. 이후 실내에서는 위치값과 Time이 모두 멈췄다. 개인 좌표/개별 시각·화면/로그는 수집하지 않았고 실내 정지의 원인·정확한 경과시간은 미검증이다. 이 상태 관찰은 기존 GPS6건/1회 탑승과 별도이며 프로젝트 앱·고정 Ride·평가 큐·통신 실패 시험을 대신하지 않는다. 사용자는10/16 외출이 어렵다고 보고했고 위치 권한은 시험 전 상태로 복구 완료했다. Codex AI가 Data99검사와 갱신된315파일 manifest PASS를 확인했다. 새 실측 없이 MIN-48/56을 Done으로 바꾸지 않는다.

이후 사용자는10/16 낮/저녁 **개양오거리·가좌주공아파트 방향에서20분 정류장 관찰**을 선택했다. 시작 시각 미정·수집 미시작이며 추가 탑승/GPS 반복 캡처를 요구하지 않는다. [MIN-56](MIN-56.md)의 다음 계획/기록 양식을 따른다. 기존 수집기의47009 도착 응답은 다른 노선 후보도 포함하지만 차량 위치는130/0만이다. 30분/최대60요청 계획을 실제 수집/목표 달성과 구분한다. 원문의30매칭·6Ride는 프로젝트 전체 목표이며 개인6회·서로 다른 노선6개로 배정하지 않는다. 같은 차량 반복을 별도 매칭으로 세는 기준은 명시되지 않아 API 행/사진 수로 달성을 주장하지 않고 실제 관찰·서로 다른 차량·대조 결과를 분리한다.

## 오늘 실행한 검사·인계 대상

10/16 오후 사용자가 진주남중학교/제일병원→개양오거리1회 탑승을 제안해 [MIN-56](MIN-56.md)에 최신 준비와 완료 조건표를 추가했다. 사용자는 탑승과20분 정류장 관찰을 서로 다른 정류장에서 따로 진행한다고 명시해 세션/시간창/원천 정류소를 분리했다. 노선/시각 미확정·수집 미시작, 기존 현장1회/GPS6건 유지다. 수집기는 확인한130/0 승차점47009/17011을 선택할 수 있게 했고 Codex AI가 Data101검사(기존99+회귀2)를 통과했다. GPSTest 인터넷 차단 중 위치값/Time 갱신과 통신 설정 복구 완료 사용자 보고1회도 추가했다. 원천 정보 미확인/사용 불가 결론과 현장 미실행을 구분하며 앱 전체 통합 성공이나 다른 팀원 회신을 Data 선행 조건으로 추가하지 않는다. 인계Done과 MIN-48/56 실측In Progress를 분리한다.

통합 Data99개 unittest를 통과했다. MIN-60 작업에서 Codex AI가 기존 Backend RatingPolicyCasesTest를 실행해 JUnit1개·내부 손계산6사례 성공을 확인했다. 현준의 GPSTest 상태 확인 외에 Backend 전체 DB/HTTP·프로젝트 앱 실기기·알림·NFC·새 버스 현장 시험은 실행하지 않았다. 각 이슈의 과거74/70/69/77/90 검사는 해당 날짜/브랜치 결과이며99와 중복 합산하지 않는다.

인계 도구는 manifest 파일/해시 일치 및 JSON 구조를 확인한다. 아래 실행 결과와 실제 PR/main 버전은 Linear에도 연결한다. 합성/오프라인 검사는 앱 실기기 통과로 표시하지 않는다.

| 받는 기존 이슈 | 전달 범위 |
| --- | --- |
| 민석 Backend MIN-57 | 원천/정규화·후보/occurrence·진행·시간/오차 공백·정적 seed·실패 fixture. 운영 적용/실차 연결은 Backend 실행 |
| 희원 Mobile MIN-58·59, 관련MIN-55 | 실제/DEMO/기기 추정·보류/소실 문구·고정 Ride 재시도·개인정보/미지원·실제 통합/알림 시험 절차 |
| 석환 Platform MIN-68 | 위 명령/manifest·버전·실패 fixture·현장 부족·기기 미실행 목록을 마지막 QA에서 재생 |
| 현준 Data MIN-66·70 | 10/19~30 데이터 의문 요청 시 근거 확인/영역 수정.10/30 이 묶음·추가 지원 기록 전달/백업 점검 |

### 인계 무결성 실행 기록

Codex AI가315개 파일의 해시/JSON 구조·고정 근거 metadata를 검증해 PASS를 확인했다. 손상 digest·누락 파일·G1 주장 변경을 메모리 사본에 넣은3개 실패 사례는 모두 거부했다. 3개 generator를 개별 프로세스로 두 번 실행해6개 산출물 byte 동일을 확인했고 이 문서의 저장소 파일 링크도 모두 확인했다. `seed_static.py` 로컬 SQLite2회 적용은2/111/121·행/ID 불변·고아FK0이었다. 종합 자료 인계와 미완료 현장 이슈의 상태를 별도로 유지한다. manifest의315개는 파일 수이며 실차 관찰/매칭/검사 수가 아니다.
