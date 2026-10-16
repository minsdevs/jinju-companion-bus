# MIN-48 · GPS 보조 확인·NFC 조건 조사

## 실내 정확도 추정값 악화·Time 갱신 정지 사용자 보고

현준/data는 현재 실내에서GPSTest를 직접 확인했고, 수평/수직 정확도 추정값8.3/5.9m →25.0/7.3m, 이후Time이 멈췄다고 보고했다. 두 앱Time 값의 간격은20초지만 전체20/40/60초 절차·실제벽시계간격·중단지속시간은 확인하지 않았다. 개인현재좌표는 받지 않았다. 정확한기기Time은 공개기록에 보존하지 않고 순서/간격/accuracy값만 남긴다. 이새 상태관찰은 좌표표본12건/탑승2회에 합산하지 않는다.

수평정확도 추정값의증가16.7m·수직1.4m는 재현 가능한 사용자보고다.25m의실제위치오차나 운영허용임계값으로 바꾸지 않는다. 원인·고정위치 여부·권한/통신설정불변·새화면원본·프로젝트앱 동작은 미확인이다. GPSTest품질악화와Time정지는 실제상태보고, Data PoC의poor-accuracy/stale/fixless 분기시험은 합성으로 구분한다.

현준은 기존하차후GPS촬영당시 다른버스들이이미떠났다고확인했다. 앞서보고한도착순서는보존하지만 동시복수버스/GPS물리시험으로세지않는다. 남은실행은여러버스가동시에있는동안현재GPS와원천후보를비교하는실험한가지다. 원천시각/버스accuracy의미와독립실오차·운영숫자는계속미확인이다. 이조건을실제로재현하기전MIN-48은In Progress다.

### 남은 실험의 최소 입력과 중지 기준

실제로같은정류장근처에버스2대이상이함께있는동안, 본인의현재GPSTest Time이갱신되는화면1장과그순간확인한노선/번호판/배치·관찰시각을남긴다. 가능하면같은장면사진을보완하되없는번호/순서는추정하지않는다. 수집은현장시각/정류장을알린뒤기존도구의정상응답을확인하고시작한다. 원천후보없음/시각·accuracy미확인도그대로비교결과로남긴다. 추가탑승이나여러노선6회·독립GPS측량·장비구매를조건으로만들지않는다. 이것은실험입력안내이며검증된운영샘플수/거리/시간임계값이아니다.

동시에버스가없거나현재GPS를얻지못하면해당물리조건은미실행이다. 늦은시각에조건이보장되지않는것을숨기지않고, 오늘실행할수없으면이한가지의담당/이유/재개조건을기존이슈에남긴다. 미실행Done·주말자동이월·다른팀원의승인/회신대기를만들지않는다.

## GPS 원본 화면2장 확인·복수 원천 후보 비교 보완

현준이 제공한 기존 차내GPSTest 화면2장을 Codex AI가 열람했다. 화면의 Time·E H/V Acc는 기존 전사와 일치했다. 한 화면의 좌표 전사에0.435m 상당의 미세 차이가 있어 원본 화면값으로 재계산했다. 기존 집계의 거리/accuracy 범위와12GPS·2회탑승 수는 변하지 않았다. 원본 이미지/좌표·개별GPS 시각은 저장소에 넣지 않고 이미지digest·집계만 보존한다.

[역방향 결과](MIN-56-reverse-results.json)의 reviewedScreenCandidateComparison에서, 검토한2표본의 앞/뒤 수신응답4개 모두같은 원천방향 이름을 가진 다른 후보5430이 사용자보고 탑승후보5444보다 가까웠다. 다른 후보거리52.440~59.423m, 대상후보거리60.490~297.149m는 비동시 원천점과 기기점의 파생 진단이다. 원천의 measuredAt/accuracy는 여전히 미확인이다. 표본2개와수신비교4개를독립4실차검증으로 세지 않으며, 실제나란한 배치·오연결률·GPS실오차·운영 거리/시간값을 증명한 것으로 해석하지 않는다. 고정HOLD 출력과 별개로 실제 자료의 거리순위를 계산한 결과다.

기존 고정후보 비교에 복수 후보 진단을 추가했다. 더 가까운 다른 후보가 있어도 원래 후보/rideId를 바꾸거나 공개자격을 올리지 않는다. 공유출력은2화면의 집계만 담아 개별GPS 좌표/시각/경로를 보존하지 않는다. 전체12GPS 중2건의 원본 화면 열람이며 새측정2건이 아니다. 버스사진1장과GPS화면2장은 다른 증거로 집계한다.

**완료 경계:** 복수원천후보 거리진단은 실행했고 실내정확도추정 악화/Time중단은 사용자보고로확보했다. 실제복수버스와GPS의동시물리시험은 미실행이다. 독립실오차/운영임계값이나앱성공을주장하지않는다. 품질상태보고는위최신절을따르며 원본화면2장을새실내시험으로세지않는다. MIN-48은 In Progress 유지.

실제 PC 검증: Codex AI Data118검사 PASS, 530파일 인계무결성 PASS, 기존43원본digest/거리·accuracy집계 불변·화면2건metadata와포함좌표/개별시각 미저장 확인. 가까운 다른후보가 있어도 원래대상불변·공개자격승격금지·공유출력privacy 회귀1건을 추가했다. 이미지원본은 로컬에 보존했고 새 API/현장/GPS표본·다른Part/API/DB/CI 변경0이다. 시작main09f9b568, 브랜치data/MIN-48-gps-screen-evidence.

## 10/16 22시 정류장 관찰 후 최신 상태

현준/data의 별도 관찰21:55~22:15/20분/10건을 Codex AI가 같은 시간대 API80응답과 대조했다. 8건은 보고된 노선·차량말미 후보 대응, 1건은 도착 원본 미출현, 1건은 현장 노선 불확실이다. [MIN-56 최신 분석](MIN-56.md)·[대조 JSON](MIN-56-stationary-results.json)·[관찰 입력](../../data/fixtures/min56-stationary-observations.json)을 따른다. 원본 전사/계산/한계/재현 도구를 인계하며, 두 수집 폴더를 두 현장 관찰로 세지 않는다. 기존2회 탑승/GPS12건은 그대로다.

**남은 검증을 완료로 바꾸지 않는다.** 해당정류장관찰에는추가GPS가없었다. 이후GPS원본화면2건의원천복수후보비교와실내품질저하보고는위최신절로보완했다. 복수실차/GPS동시조건·독립실오차·전체번호판유일성은미검증이며 MIN-48은남은동시물리사례때문에 In Progress를유지한다. Data PoC의 합성 실패 재생과 실제 기기 상태 보고는 각각의 유효한 증거로 보존한다. 원천의 측정시각/accuracy 공백 때문에 운영 임계값은null/UNVERIFIED이며 고정HOLD를 관측 실패율로 읽지 않는다. 새 팀 GPS 기능 중단 결정을 주장하지 않는다.

남은동시물리관찰담당은현준/data, 원천수집/비교담당은Codex AI다. 같은시간의실제상황을확보해비교하되없는원천측정시각/accuracy를채워넣지않고공백도시험결과로남긴다. 이번 관찰 기록만으로 이 항목을 면제하거나 새 개인 탑승 횟수를 배정하지 않는다. Backend/Mobile 앱 구현·통합 검증은 기존MIN-57/58/59, Platform 재현은MIN-68로 넘긴다. 인계 자료 이용은 다른 사람 승인/회신을 기다리지 않는다.

## 이전 기록 (아래 준비/마감 표현은 위 결과를 적용)


현준/data · 최초2026-10-13 / 갱신2026-10-16 Asia/Seoul · 실행 주체 현준 요청의 Codex AI · **Data 조사·판정 마감, LIVE GPS 확인 보류**

## 10/16 최종 조사 판정과 근거 범위

**판정의 주체/권한:** 아래 ‘GPS 자동확정 보류·NFC 비활성’은 현준/data 작업을 수행한 **Codex AI의 기술 권고**다. 이 자료로 자동확정의 근거를 검증하지 못했다는 의미다. 팀이 새로 GPS 기능 중단을 결정했다는 사실은 확인하지 않았고 서버/앱의 기능·설정도 변경하지 않았다. 기존 팀 정책은 [Linear01의 Q08·10·63/Q51](https://linear.app/minsdevs/document/01-작업-규칙ai-사용개발-상세-기준-8cf3f6a18d68)의 GPS 보조 근거·근접만으로 CONFIRMED 금지·모호한 후보 보류·재시도 대상 불변이다. 운영 적용/제품 범위 변경은 민석의 결정 영역이며, 그 회신을 Data 자료 인계의 완료 조건으로 추가하지 않는다.

**오늘 마감과20분 관찰:** Data 인계는 확보한 원본·실측·실행 결과와 미확인을 구분해 넘기는 범위다. 기존 이슈에 고정된20분 정류장 관찰 의무는 없으며, 여러 차량의 전체 번호판↔API 대응을 추가 확보하려고 제안한 보완안이다. 현재 미실행으로 보존하고 완료 수에 합산하지 않았다. 다른 차량의 정확한 매칭·독립 실제 오차·모든 물리조건 검증 완료를 주장하지 않는다. 향후 구체적인 데이터 의문/추가 근거가 생기면MIN-66에서 해당 조건을 재검증한다. 제품 기능 중단을 임의로 확정해 현장 의무를 면제한 것으로 해석하지 않는다.

**권고는 LIVE GPS 자동확정 보류·NFC 선택 기능 비활성이다.** MIN-56 양방향/다른 시간대2회 사용자 탑승 보고·GPS12건(차내8)과 공개 원천을 대조했다. [정방향 결과](MIN-56-results.json)·[역방향 결과](MIN-56-reverse-results.json)·[실측 집계/재현](MIN-56.md)을 따른다. 보고 기기는 Galaxy S26 Ultra/Android16이며 원본 화면은 미열람이다.12건 모두 LIVE 확정 보류·도구 확정0, 공개자격false다. 새 역방향 자료에 맞춰 운영값을 조정하지 않았다.

| 조사 조건 | 실제 확보/실행 | 한계·후속 범위 |
| --- | --- | --- |
| 한 차량·정차/진행·다른 방향/시간대 | 사용자 전사12건/차내8, 같은130·말미5444 후보 고정 대조; 입력 일관성 오류0 | 전체 번호판/공급자 간 유일성·버스observedAt/accuracy·독립 실오차 미확인 |
| 복수 차량 | 개양 도착/도로 앞뒤130→13?→탑승130 보고. 정확히 나란한 복수 후보는 합성fixture 실제 실행/HOLD | 앞 두 번호판 미확인; 정확히 옆으로 나란히 선 물리시험·독립 세 차량 매칭 미실행 |
| 큰 오차·값 정지 | GPSTest 실내 위치값/Time 정지 보고; poor-accuracy/no-current-fix/stale 합성 분기 실제 실행 | 실내 원인·독립GPS실오차 미측정. 역방향 최대405.124m 비동시 원천점 차이를 GPS실오차로 부르지 않음 |
| 위치 거부·복구 | GPSTest 권한 필요 안내→원래 권한 복구→위치/Time 재갱신1회 사용자 보고 | 프로젝트 앱 권한UI/OS로그 미검증; 거부 입력/HOLD는 Data PoC 실행 |
| 통신 차단·복구 | GPSTest 인터넷 차단 중 위치/Time 갱신·설정 복구1회 보고; offline/HOLD·고정Ride/평가 재시도 합성 검사 | 프로젝트 앱·서버 통신·큐 실기기 통합은MIN-58/59 범위 |
| NFC | 조건표·활성/미지원/허가/오프라인/폐기/재사용9개 합성 분기 실행 | 태그/설치 허가 미확보·물리읽기0. 선택 조건 조사이며 구매/설치 성공을 주장하지 않음 |

GPS25개 합성은SUPPORTS_ONLY2/HOLD19/REJECT_INPUT3/GEOMETRY_CONTRADICTS1, NFC9개는TEST_MAPPING_ONLY2/HOLD7 그대로다. 합성34개와 실제 전사12건을 합산하지 않는다. 재시도는 원래rideId/vehicleId/평가본문을 고정하고 변경을 거부했다. 이는 Data PoC 실제 실행 결과이며 앱 큐의 실기기 성공은 아니다. Codex AI가 전체Data111검사를 통과했다.

**수치 권고:** 버스 원천 관측시각/accuracy와 독립 신원이 미확인이라 연속 샘플·거리/시간/정확도 운영값을 산출할 수 없다. 전부null/UNVERIFIED로 인계하고 LIVE 자동확정을 사용하지 않는 것으로 권고한다. 이슈 지시의 ‘지표를 측정하지 못하면 미확인·공개평가 제외’를 적용한 부정적 조사 결론이다. 실측/합성/미실행 범위를 표에 남겼으며 모든 물리조건을 통과했다는 완료 판정은 하지 않는다. 연구 산출물·실행·판정·인계를 마감하고 원천 근거가 달라지면MIN-66에서 해당 부분을 재검증한다. 앱 전체 성공·다른 팀원 회신·추가 개인 탑승 횟수를 Data 선행으로 두지 않는다.

민석MIN-57에는 정류장/차량 evidence와 시각 공백, 희원MIN-58/59에는 동의·거부·정지Time·기기추정·불변 재시도, 석환MIN-68에는 공개 원본·실패fixture·미검증 목록을 인계한다. 아래 준비/부분 진행/In Progress는 당시 기록이다. 최신 집계는 [decision JSON](MIN-48-decision.json)·[results JSON](MIN-48-results.json)을 따른다. 개인 좌표/개별GPS·승하차 시각은 공유하지 않는다.

**10/16 17:19 수집 시작:** 사용자가 출발/역방향130번 예정 보고와 API 수집 시작을 요청해 Codex AI가 진주남중 역방향 도착17011+위치130/0 수집을 실제 실행했다. 첫2응답 정상·process 생존·COLLECTING을 확인했으며 종료 경계18:19:05 KST다. [MIN-56 진행 기록](MIN-56.md)을 따른다. 새 개인 GPS/실제 승차 보고·최종 수집수는 아직 미확보이며 별도20분 정류장 관찰은 시작하지 않았다. 아래 오후 준비 문구는 수집 전 시점의 기록이다.

**10/16 오후 최신 제안:** 사용자가 진주남중학교/제일병원→개양오거리1회 탑승 관찰을 제안했다. 노선/시각은 나중에 원격접속으로 전달할 예정이며 [MIN-56 역방향 준비/완료 조건표](MIN-56.md)를 따른다. 사용자는 탑승과20분 정류장 관찰을 서로 다른 정류장에서 따로 진행한다고 명시했다. 수집은 모두 미시작이다. GPSTest에서 인터넷 차단 중 위치값/Time 갱신과 통신 설정 복구 완료를 사용자 보고로 추가했다. 앱 전체 Ride/평가 큐/알림 실기기 통합을 Data 완료의 선행으로 추가하지 않고, Data PoC의 실제 실행·현장 근거·합성·미실행을 구분한다. 현재 새 버스 현장 결과가 없어 이슈 상태는 유지한다.

**결정: LIVE GPS 확인 보류, NFC 선택 기능 비활성.** GPS 근접·동행이나 정적 NFC 태그 매핑을 차량 신원/실제 탑승 인증으로 쓰지 않는다. 10/15 MIN-56에서 사용자 수정 전사 GPS6건(차내4)·실제1회 탑승 보고와 Galaxy S26 Ultra/Android16 사용자 보고를 확보했다. 10/16에는 GPSTest에서 위치 권한 거부·복구 및 실내 위치값/Time 정지 상태를 현준이 확인했다. 프로젝트 앱의 권한 처리·fix 상실·통신 실패 시험은 미실행이다. 원본 화면 미열람, 물리 NFC 읽기0·태그/설치 허가 미확보다. 다른 방향/시간대·복수차량·큰 오차 조건도 미완료다. 확인 시점에는 외출이 어려웠으나 이후 사용자는10/16 낮/저녁에 개양오거리에서20분 정류장 관찰이 가능하다고 제안했다. 시각은 미정이며 [다음 MIN-56 관찰 계획](MIN-56.md)을 따른다. 추가 탑승 횟수를 강제하거나 다른 팀원 승인/회신을 기다리는 조건은 없다.

10/16에는 최신 main `2b1d527`을 병합해 MIN-52/60과 한 버전에서 검사했다. 아래10/13 측정표의GPS0건은 해당 과거 원본 감사의 결과다. 현재 부분 현장 결과는 [MIN-56 PR29](https://github.com/minsdevs/jinju-companion-bus/pull/29)·별도 집계를 따른다. 이 보고서의25개 GPS 비교는 계속 합성이며 실제 전사6건과 합산하지 않는다. 운영값은null/UNVERIFIED·G1 FAIL_FOR_LIVE다.

근거는 [MIN-48](https://linear.app/minsdevs/issue/MIN-48), Linear 00/01의 Q51/Q63, [MIN-37](MIN-37.md)·[MIN-39](MIN-39.md)·[MIN-43](MIN-43.md), 최신 main `67a80c8`의 MIN-49 구현·OpenAPI1.0.0이다. 브랜치 `data/MIN-48-gps-nfc-evidence`는 최신 origin/main에서 시작했다. 다른 Part 코드·API/DB 계약·운영 설정은 변경하지 않았다.

## 산출물과 재현

| 파일 | 내용 |
| --- | --- |
| [gps_crosscheck.py](../../data/gps_crosscheck.py) | 일시적 입력의 거리·원형 방향·후보 모호성·시각·accuracy·이동 비교 PoC. 사용자 좌표를 저장/출력하거나 Ride를 수정하지 않음 |
| [gps_cases.py](../../data/gps_cases.py) | 명시적 합성 사례 생성 및 기존 공개 버스 원본 필드 프로필 |
| [min48-synthetic.json](../../data/fixtures/min48-synthetic.json) | GPS25개 합성 시나리오. 숫자는 SYNTHETIC_TEST_ONLY이며 운영 권고 아님 |
| [min48-contract-examples.json](../../data/fixtures/min48-contract-examples.json) | 기존 BoardRideRequest/RatingRequest 예시·기대 fragment·현재 계약의 시각 정보 공백 |
| [MIN-48-results.json](MIN-48-results.json) | 원본 필드 프로필, GPS/NFC 합성 결과, 평가 재시도 불변성 검사 |
| [MIN-48-decision.json](MIN-48-decision.json) | 보류 판정·미확정 설정·NFC 조건·남은 행동과 재개 조건 |
| [test_gps_crosscheck.py](../../data/test_gps_crosscheck.py) | 근접만으로 승격 금지·후보/시간/오차 실패·재시도·출력 최소화 회귀 검사 |

저장소 루트, Python3.11.9 표준 라이브러리만 사용한다. API 호출·기기 위치 접근·NFC 스캔·추가 패키지 설치는 없다.

```powershell
python -B data/gps_cases.py
python -B -m unittest discover -s data -p 'test_*.py'
```

첫 명령은 합성 fixture/파생 보고서를 재생성한다. 향후 동의된 입력을 메모리에서만 처리하려면 `python -B data/gps_crosscheck.py --ephemeral-stdin`에 일시적 JSON 배치를 전달한다. 프로그램은 최대16프레임/100,000문자의 도구 상한을 두고 raw 좌표·전체 경로를 파일/표준출력/로그에 남기지 않는다. 이 상한은 운영 수집 주기·표본 수 권고가 아니다. 현재 운영 policy가 UNVERIFIED이므로 이 경로도 LIVE 긍정 판정을 하지 않는다. 개인 GPS 원본을 Git·Linear·채팅에 올리지 않는다.

## 10/13 측정표: 당시 실제 자료와 합성 시험

추가 공공 API 요청은0회다. MIN-43의 10/08 저녁 Jinju120/0 공개 위치12응답을 다시 읽었고 입력 파일별 UTF-8 LF SHA-256을 보고서에 기록했다. 과거 버스 좌표와 현재 사용자 위치를 같은 시각 자료처럼 비교하지 않았다.

| 자료/검사 | 분모와 실제 결과 | 한계 |
| --- | --- | --- |
| 과거 버스 위치 원본 | 12응답, 208행, 좌표 있음208/208 | 같은 차량 반복 포함. 현장 GPS 오차/정확도 측정 아님 |
| 원천 accuracy 필드 | 있음0/208 | 사용자 accuracy를 버스 accuracy로 복사하지 않음 |
| 검증된 원천 관측시각 | 0/208 | altrDtm은 수정일시 원형, 의미/타임존 미확인. fetchedAt 대체 불가 |
| 동의된 현재 사용자 GPS | 0건 | 현장 측정 불가로 미실행. 기기/OS·실측 오차 미확보 |
| 독립 실제 차량 정답 | 0건 | 버스 탑승/차량 식별 정확도 주장 불가 |
| GPS 합성 사례 | 25개: SUPPORTS_ONLY2 / HOLD19 / REJECT_INPUT3 / GEOMETRY_CONTRADICTS1 | 전부 합성. 성공률·오연결률·현장 수용률 아님 |
| NFC 합성 조건 | 9개: 테스트 매핑만2 / 보류7 | 물리 태그 읽기/복제/재사용 실험 아님 |
| 실제 기기 권한·통신 단절·NFC | 0건 | 합성 분기 재현과 실기기 동작을 구분 |

GPS 합성 입력 중 sourceMode LIVE 사례는 “시험 숫자를 LIVE에 적용하면 거부”를 확인하기 위한 값이며 실제 LIVE GPS 샘플이 아니다. 출력에 evidenceOrigin을 함께 보존한다. 독립 정답이 있다고 가정한 DEMO1개는 기존 CONFIRMED가 유지될 수 있음을 검사할 뿐 새 GPS 인증 성공이 아니다. 나머지 근접 사례는 SUPPORTS여도 UNCERTAIN/UNMATCHED를 올리지 않는다. 모든 결과의 publicEligible은 false다.

## ADR-048: GPS 판정과 운영값

GPS는 보조 근거이며, 같은 정류장에 선 사람·나란히 선 버스·반대편 버스·큰 오차·캐시된 위치를 구분하는 신원 수단이 아니다. 여러 후보가 남으면 가장 가까운 버스를 자동 선택하지 않고 고정된 rideId/vehicleId를 유지하며 보류한다. 후보 소실도 새 차량 선택이나 자동 하차로 바꾸지 않는다. 실제 source direction의 `drct`/`drctNm` 대응은 MIN-52에서 검증할 사항이다.

PoC는 다음을 따로 검사한다.

1. 위치 사용 동의·권한, 정밀/대략 상태, 현재 fix 유무와 mocked 표시.
2. 고정된 노선·방향·차량 후보, 동일 ID 중복/소실, 방향 매핑의 확인 여부.
3. 사용자 측정시각·버스 관측시각·accuracy, 나이·시각 차이·중복/역전/간격.
4. 거리 및 명목 오차 반경, 복수 근접 후보, 진행 순서·이동 거리·방향의 합성 비교.

Haversine 구면 거리(평균 반지름6,371,008.8m)와 시작/끝 방향은 진단 계산이다. `distance ± (deviceAccuracy + busAccuracy)`는 명목 반경으로 만든 참고 구간이며 실제 오차의 보장 상한/신뢰구간이 아니다. Android의 horizontal accuracy는68% 수준의 추정 반경이고, bearing은 기기 자세와 다른 이동 방향이며 유효성 확인이 필요하다. 단일 기기의 경과시간 비교에는 monotonic 시각을 쓸 수 있지만 서로 다른 기기/재부팅 간 값을 직접 비교할 수 없다. [Android Location 공식 문서](https://developer.android.com/reference/android/location/Location).

Expo SDK57은 LocationObject의 timestamp와 coords.accuracy/heading 등을 구분하고 마지막 알려진 위치가 최신이 아닐 수 있음을 설명한다. foreground 권한과 full/reduced 또는 fine/coarse 상태를 확인해야 한다. 현재 Mobile은 Expo57.0.27이며 `expo-location`이 의존성에 없고 위치 버튼은 Mock이다. 앱을 수정/설치하지 않았으며 새 SDK 기능을 현재 앱에 있다고 가정하지 않았다. [SDK57 Location](https://docs.expo.dev/versions/v57.0.0/sdk/location/), [Apple Core Location](https://developer.apple.com/documentation/corelocation).

| 운영/검증 항목 | 값 | 판정 근거·재검토 조건 |
| --- | --- | --- |
| jinjubus.gps.evidence-max-distance-m | null/UNVERIFIED | 실제 버스/정류장 거리와 오연결 관찰 없음. 독립 정답과 여러 환경 비교 후 재검토 |
| jinjubus.gps.max-accuracy-m | null/UNVERIFIED | 사용자 기기/OS 오차 표본과 버스 오차 없음. 플랫폼 의미/오차 범위 확인 후 재검토 |
| 필요한 연속 샘플 수 | null/UNVERIFIED | 정차·이동·복수 차량의 실측 없음. 누락·주기·배터리/수집 조건과 함께 검토 |
| 원천/기기 나이·시간차·최대 간격 | null/UNVERIFIED | 원천 관측시각 의미/타임존과 장치 시계 비교 근거 필요 |
| 최소 이동거리·방향 차이 | null/UNVERIFIED | 정차 흔들림과 실제 동행 구분 근거 필요. 좌표 변화만으로 동행 확정 금지 |

합성 policy의 50m·30m·10초·2초·5초·3샘플·10m·30도는 분기 시험 숫자다. Backend의 기존 합성 시험도50/30을 사용하지만 운영 기본값의 근거가 아니다. LIVE 입력에서는 시험 policy 자체를 거부하고, 운영 policy는 숫자를 모두 null로 유지한다.

## 기존 DTO/구현과의 차이

현재 BoardRideRequest는 `method`와 선택적 `deviceLocation={lat,lng,accuracyM}`만 받는다. **측정시각이 없다.** Backend `GpsEvidence.evaluate`는 움직이는 버스가 아니라 탑승 정류장의 좌표와 비교한다. 서버 수신시각을 GPS 측정시각으로 간주하거나 이 정류장 근접 근거를 차량 동행 인증으로 읽으면 안 된다.

PoC의 measuredAt/bus observedAt/accuracy/sequence/directionMappingVerified는 **Data 검증 입력**이며 기존 HTTP 요청 필드가 아니다. client가 서버 verificationResult나 확인된 vehicleId를 자유롭게 제출하는 구조로 확장하지 않는다. 기존 API request에 임의 필드를 추가하지 않았고, 시각 정보 전달·서버 원천 연결·정류장/차량 evidence 분리는 민석이 MIN-49/57에서 검토한다. 지금은 INCONCLUSIVE/UNAVAILABLE·G1 FAIL_FOR_LIVE를 유지한다.

[계약 예시](../../data/fixtures/min48-contract-examples.json)는 사용자 확인+합성 위치, 권한 거부로 위치 생략, NFC 요청의 소스상 예상400을 제공한다. 새 HTTP 테스트는 실행하지 않았다. GPS가 없어도 정적/DEMO 기본 흐름과 수동 선택을 사용할 수 있어야 하며, 현장 보조 확인이 어렵다는 이유로 NFC를 필수화하지 않는다. PoC의 보수적 확인 시도 결과는 기존 서버 Ride의 상태를 실제로 변경하지 않는다.

## 오프라인 표시와 평가 재시도

오프라인 위치는 **‘기기 추정’** 표시이며 서버 확인된 차량·원천 최신 위치·공개 평가 자격을 뜻하지 않는다. 지도/진행 예상과 평가 전송은 독립 작업이다. 원래 rideId와 그 Ride에 묶인 vehicleId, 원래 평가 body를 재사용하고 GPS로 후보를 다시 골라 바꾸지 않는다. 다른 body는 재시도와 구분한다.

현재 평가 API는 `POST /api/v1/rides/{rideId}/rating`, body는 score/reasonCodes/선택적 otherText다. vehicleId나 GPS를 body에 보내지 않는다. 같은 Ride·같은 body는 서버의 기존 평가를 돌려주는 계약이고 다른 body는409다. 평가용 Idempotency-Key 헤더를 새로 요구하지 않는다. 재시도 fixture의 vehicleId는 로컬 Ride context이며 요청 body 필드가 아니다. 실제 큐/앱 동작은 Mobile 담당 구현·통합 시험 대상이다.

## NFC 도입 조건과 제한

NFC는 P1 선택 PoC이며 현재 Backend는 NFC 탑승 요청을400으로 거부한다. 10/13에는 기기 OS도 미확보였으나10/15 Android16 사용자 보고를 확보했다. 테스트 태그·버스 설치 허가는 여전히 미확보다. 실제 태그 읽기/기기 호환/설치/복제 시험·결제·태그 구매는 수행하지 않았다. 지금 조사에는 구매가 필요하지 않다.

| 항목 | 조사 결과/진행 조건 |
| --- | --- |
| Android | NFC 하드웨어 접근 permission과 runtime adapter 유무/활성 상태 확인. 선택 기능이면 NFC 미지원 기기를 기본 흐름에서 배제하지 않음. 실제 단말·태그로 별도 시험. [NFC basics](https://developer.android.com/develop/connectivity/nfc/nfc) |
| iOS | 지원 기기에서 readingAvailable 확인, NFC Tag Reading capability/entitlement·NFCReaderUsageDescription과 서명/개발 빌드 확인. 사용자 OS/기기 미확보로 호환성 판정은 미실행. [Core NFC](https://developer.apple.com/documentation/corenfc/), [태그 읽기 앱](https://developer.apple.com/documentation/corenfc/building-an-nfc-tag-reader-app) |
| RN/Expo | 현재 NFC native module 미설치. Owner가 SDK57 호환성을 검토하고 native module/config 변경 시 개발 빌드를 다시 검증. 라이브러리를 임의 설치/확정하지 않음. [Expo development builds](https://docs.expo.dev/develop/development-builds/introduction/) |
| 태그 payload | 제안은 서버가 발급한 불투명 랜덤 tagId만 포함하고 차량·활성/폐기·테스트 범위는 서버가 매핑. 앱이 태그에 적힌 vehicleId를 신뢰하지 않음. 새 API/DB 구조 구현은 하지 않음 |
| UID | Android 문서는 UID가 고정되지 않거나 없는 태그도 설명한다. 하드웨어 UID를 인증 비밀/영구 사용자·차량 ID로 쓰지 않음. [Tag.getId](https://developer.android.com/reference/android/nfc/Tag.html) |
| 설치 허가 | 차량/장소 관리 주체의 허가가 확보된 테스트 위치·태그만 사용. 태그 확보·허가 범위·부착/철거 담당·시험 차량을 기록. 현재 모두 미확보 |
| 복제·재사용 | 정적 NDEF의 같은 tagId를 읽어 서버 매핑이 같아도 물리 태그 위치/탑승을 증명하지 못한다는 설계 판단. 정적 토큰만으로 replay 방지가 되지 않음. 이번 합성 재사용 예시는 암호학적 태그 인증/실물 복제 시험이 아님 |

NFC 합성 조건9개는 활성/미지원/허가 없음/오프라인/폐기/다른 차량 매핑/같은 태그 재사용/LIVE 미승인을 재생한다. 정상 매핑과 같은 태그 재사용도 TEST_MAPPING_ONLY·UNCERTAIN·publicEligible=false다. 이는 NFC가 실제 버스에 설치되었다거나 실제 탑승을 확인했다는 주장이 아니다.

## 10/13 최초 실행 결과와 남은 필수 확인

Data 전체 **74개 unittest가 통과했다.** 이 중 새 GPS/NFC12개 및 stdin 출력 검사1개는 합성/오프라인이다. 원본 프로필12응답/208행·좌표208/accuracy0/검증된 관측시각0을 대조했다. raw 좌표 없는 출력과 임의 중첩 metadata 제외, 입력/rideId/vehicleId 불변, 운영값 미확정, 복수 후보/정차/오차/권한/오프라인 보류, 시간/진행 오류와 재시도 변경 거부를 확인했다. 파생 보고서/합성 fixture 2파일은 재생성 전후 byte가 동일했다. 계약 예시의 기존 요청 필드·필수 필드·rating 경로·score 범위와 알려진 로컬 인증값 미포함도 검사했다. 이는 전체 JSON Schema 검증이나 HTTP/실기기 통합 시험을 대신하지 않는다.

실측 재개 시 현준/data가 준비할 최소 기록은 기기/OS·위치 권한/정밀 상태·수집 목적 동의, 같은 시각대의 독립 차량 정답, 원천 관측시각/방향/오차 의미, 나란히/정차/이동/권한/통신 사례별 결과다. 사용자·버스의 같은 노선/진행/시각/accuracy를 비교하되 전체 GPS 경로를 영구 저장하지 않는다. 정확도/오연결 수치는 실제 정답 표본과 분모가 생긴 뒤에만 작성한다. 현재 이 조건이 없어 운영 권고값을 제시하지 않는다.

남은 행동·담당·재개 조건:

- **현준/data:** 사용자가 가능한 현장·기기와 동의된 현재 샘플/독립 정답을 확보한 때 실측표를 채우고 MIN-48 첫 완료 조건을 재검증한다. 지금 사용자에게 같은 자료를 반복 요청하지 않는다.
- **민석/backend MIN-49/57:** source/measurement time 및 정류장/차량 evidence 경계를 검토하고, 근거 미확인 동안 기존 설정을 비워 둔다. 새 계약/운영 구현과 공개 자격 적용은 Backend 범위다.
- **희원/mobile MIN-50/64:** 동의·정밀/대략·거부·오프라인 표시와 immutable 평가 재시도를 실기기에서 검사한다. NFC는 태그/허가/native 환경 확보 후 선택 PoC만 한다.
- **석환/platform MIN-68:** 인계된 합성 실패 fixture를 재생하되 이를 실기기 성공으로 합산하지 않는다.

확인 순서: `python -B data/gps_cases.py` → `MIN-48-results.json`의 과거 source audit·합성25개·별도 MIN-56 전사6건 구분 → side-by-side/stationary/offline 사례의 HOLD와 고정 ID 확인 → 전체 unittest → decision JSON의 null 설정/재개 조건 확인. 필수 현장 조건이 남아 MIN-48은 In Progress이며 LIVE 지원을 승인하지 않는다. MIN-52의 계산 실험은10/15 main/Done이며 MIN-48의 운영값 미확정을 그대로 유지했다.

## 10/16 통합 검사·산출물 병합

최신 main2b1d527의 MIN-52/60과 합쳐 **Data90개 unittest가 통과**했다. 개인 GPS 좌표/개별 촬영 시각은 추가하지 않고 MIN-56의1회/6전사 표본·원본 미열람·Android16 사용자 보고만 참조했다. report의 historicalSourceAudit GPS0은10/08 원본 감사의 한정된 결과이며 currentFieldObservation의6과 구분한다. 25개 GPS·9개 NFC 합성 결과와 운영null 정책은 동일하다. 코드·조사·현재 부분 증거를 PR25로 main에 인계하며, PR 병합이 MIN-48의 현장 완료나 실제 NFC 성공을 뜻하지 않는다. 추가 현장 일정은 미정이고 남은 행동/담당/재개 조건을 Linear에 유지한다.

## 10/16 휴대폰 권한·실내 상태 확인

현준/data가 Galaxy S26 Ultra/Android16의 **GPSTest**를 직접 조작하고 채팅으로 결과를 보고했다. Codex AI는 절차 안내·기록·기존 오프라인 검사를 수행했다. 앱 버전·정밀/대략 권한의 원래 세부값·GNSS 로그·원본 화면은 확보하지 않았다. 새 개인 좌표나 개별 측정시각은 수집하지 않았으며, 아래 상태 관찰을 기존 MIN-56 GPS6건이나 탑승/매칭 수에 합산하지 않는다.

| 순서·조건 | 현준의 실제 보고 | 확인 범위와 한계 |
| --- | --- | --- |
| 처음 실내에서 실행 | 위치값이 나오지 않음 | 실내라는 조건과 표시 상태만 확인. 원인·fix 상태를 로그로 판정하지 않음 |
| 창가/베란다에서 권한 거부 전 | 위치값이 나오고 Time 갱신 | 권한 거부 전 양성 기준. Time 의미·좌표 최신성/정확도의 독립 검증 아님 |
| GPSTest 위치 권한을 허용 안 함으로 변경 후 다시 실행 | GNSS 데이터 접근에 위치 권한이 필요하며 없으면 정보를 보낼 수 없다는 팝업 | 사용자 설명을 요약했으며 정확한 팝업 원문은 미검증. 처음의 ‘앱이 안 켜짐’ 보고는 이 안내가 뜬 상태로 정정. 앱 crash·서버 전송 실패를 확인한 결과가 아님 |
| 위치 권한을 시험 전 설정으로 복구 후 다시 실행 | 위치값이 표시되고 Time도 다시 갱신 | 권한 거부/복구1회 확인. 원래 권한으로 복구 완료 |
| 복구 상태에서 앱을 켠 채 실내로 이동, 약1분 뒤 확인하도록 안내 | 위치값과 Time이 모두 멈춤 | 좌표 미변화만으로 정차/새 fix를 판정하지 않음. 정확한 경과시간·위성/fix 상태·오래된 값 보존 원인은 미검증 |
| 10/16 오후 위치값/Time 갱신 확인 후 Wi-Fi·모바일 데이터를 약30초 끄고 확인하도록 안내 | 인터넷을 끈 상태에서도 위치값/Time 갱신, 통신 설정 복구 완료 | GPSTest 상태의 사용자 보고1회. 정확한 경과시간·네트워크/위치 로그·원천 최신성·프로젝트 앱/서버·평가 큐 동작은 미검증 |

재현 순서는 권한 있는 GPSTest에서 위치값/Time 갱신 확인 → 앱 위치 권한만 거부 → 권한 필요 안내 확인 → 원래 권한으로 복구하고 재갱신 확인 → 실내에서 값/Time 변화를 확인하는 순서다. 네트워크·휴대폰 전체 위치 설정은 시험 대상으로 변경하지 않았다. 현재 권한은 복구돼 있으며 추가 탑승을 요구하지 않았다.

위 최초 권한 시험 후 별도로 인터넷 차단/복구를 확인했다. 휴대폰 원격접속 중에는 실행하지 않도록 안내했고, 현준은 Wi-Fi·모바일 데이터를 끈 상태에서도 위치값/Time이 갱신됐으며 두 통신 설정을 원래대로 복구했다고 보고했다. 추가 좌표·화면·로그는 수집하지 않았다. 오프라인 기기 위치 표시를 서버 확인/공개 자격으로 승격하지 않는 기존 판정과 연결하며, 이미 끝난 권한/통신 설정 시험은 반복 요구하지 않는다.

**인계 판정:** 권한 없는 위치 입력은 UNAVAILABLE, 값이 남아도 측정시각 갱신을 확인할 수 없으면 현재 GPS로 승격하지 않고 보류해야 한다. 기존 `permission-denied`·`no-current-fix`·`stale-samples` 합성 fixture가 이 정책을 검사한다. GPSTest 관찰에는 프로젝트 Ride/차량/버스 API 세션이 없으므로 rideId/vehicleId 불변·평가 큐·프로젝트 앱의 권한 UI를 실제 검증했다고 기록하지 않는다. 실내에서 Time이 멈춘 관찰도 원인까지 확인한 ‘GNSS fix 상실 성공’과 구분한다. MIN-48의 전체 현장 완료 조건은 계속 미충족이다.

최신 main `b62faa32db26b37933ac32894ac6c1d62272350d`에서 `data/MIN-48-device-permission-observation` 브랜치를 시작했다. 기록/decision JSON과 MIN-63 인계 manifest만 갱신했다. Codex AI가 전체 unittest **99개 통과**를 확인했다. 기존 manifest는 변경 감지로 예상대로 실패했으며, 새 근거 검토 후 `python -B data/handoff_bundle.py --write`와 기본 검증 명령으로 **315파일 PASS**를 확인했다. 새 코드를 추가하거나 합성 fixture를 실측으로 바꾸지 않았다. Mobile MIN-55/58/59와 Platform MIN-68에는 권한 복구 절차·정지된 Time 사례·프로젝트 앱 미실행 한계를 전달한다. 다른 방향/시간대·복수차량·큰 오차의 Data 현장 보완은 현준이 관찰 가능해지고 같은 시간대 원천 수집을 준비했을 때 재개한다. 프로젝트 앱 권한/통신·평가 큐의 실제 확인은 기존 Mobile 통합 이슈 범위다.
