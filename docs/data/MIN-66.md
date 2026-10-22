# MIN-66 · 기존 Data 산출물 재검증

2026-10-22 Asia/Seoul · 현준/data 요청 · 실제 실행: Codex AI.
최신 `origin/main` `959c9b03ae74225cc3a9b1d3277c9d2e1f96819a`에서
`data/MIN-66-revalidation`으로 시작했다. 사용자 요청에 따른 일회성 재검증이며 매일 작업을 추가하지 않는다.
MIN-66의 10/30까지 조건부 지원 전체를 완료 처리하지 않는다.

## 판정

기존 저장 원본 기반 Data 결과는 재현됐다. 동시 GPS 분석기의 잘못된 좌표 입력 처리 결함 1건을 발견해 수정했다.
수정 후 Data unittest 124개·Backend 관련 검사 17개·최종 인계 manifest 1,184파일 PASS.
기존 실측 수치·지원 범위·G1 판정은 변경하지 않았다.
이는 현재 공공 API의 가용성, 실기기 앱 전체 동작 또는 LIVE 하차 알림의 완료 판정이 아니다.

| 범위 | 이번 실행·확인 | 결과와 한계 |
| --- | --- | --- |
| MIN-37 API 요청/프로필 | 저장 원본 프로필 재계산, 요청 감사, probe 회귀 | 프로필 JSON 동일. 오류·빈 응답·입력 검증은 오프라인 검사이며 새 API 호출 없음 |
| MIN-39 후보 대조 | 8사례 전체 보고서를 JSON 직렬화 후 저장본과 대조 | 동일. 내부 tuple과 JSON list 차이는 직렬화로 정규화. 독립 차량 신원 확인으로 승격하지 않음 |
| MIN-43 시간/예산 | 두 세션 지표·호출 예산 재생성 | 기존 2개 JSON 변경 없음. 수신 시각을 관측 시각으로 바꾸지 않음 |
| MIN-44 정적 seed | SQLite 임시 DB 두 번 적재, ID/FK 검사 | 노선 2·정류장 111·경유 121, 동일 ID/행 유지, FK 오류 0. PostgreSQL 실행과 구분 |
| MIN-48 GPS/NFC | 합성 결과 재생성, 권한/통신/복수 후보·고정 ID 회귀 | 기존 결과 동일. 새 현장/실기기/NFC 실험 없음 |
| MIN-52 정류장 진행 | 저장 응답 4개·합성 37개 재생성 | 동일. 합성 DEMO 정상 4, HOLD 28, 입력 거부 5. 모두 HOLD라서 통과한 것이 아님 |
| MIN-56 현장 근거 | 두 탑승 원천 프로필·별도 정류장 관찰 재계산, 원본 digest 검증 | 기존 결과 동일. 정류장 10사건 중 부분 대응 8·누락 1·노선 불확실 1 유지. 개인 GPS 거리 전체 재계산은 미실행 |
| MIN-60 평가 정책 | 손계산 6·경계/제외 20 재생성, 분수/분모·중복 회귀 | 동일. 7일 반감기·30일 경계·최소 5건·HALF_UP 유지 |
| MIN-63 인계 | 수정 전 manifest 1,183파일 대조 | PASS. 코드·기록 변경 검토 후 manifest 갱신. 파일 수는 실측 표본 수가 아님 |
| 노트북 | MIN-37 1개·MIN-43 3개 코드 셀 순차 실행 | 일반 Python에서 PASS. Jupyter 커널/뷰어 실행은 미실행 |

## 발견한 결함과 수정

`data/concurrent_gps_audit.py`의 거리 함수가 NaN·위도 91·bool 좌표를 거부하지 않았다.
예를 들어 합성 입력 `(0, 0)`과 `(NaN, 0)`에서 약 20,015,087m라는 유한 거리까지 반환했다.
원천 좌표 문자열을 float로 바꾸는 경로에서도 발생했다. HOLD/공개 제외는 유지되지만 분석 거리 자체가 잘못될 수 있는 Data 결함이다.

폰/버스/차량 간 거리 계산 전에 좌표 쌍의 자료형·위경도 범위를 검사하도록 수정했다.
잘못된 원천 값은 `INVALID_COORDINATES`로 거부하며 정상 숫자 문자열은 계속 처리한다.
회귀 2개를 먼저 추가해 수정 전 실패를 확인했고, 수정 후 정상 원천 입력과 오류 입력을 모두 검사했다.
10/17 동시 관찰 수집 폴더의 **버스 위치 2,434행**은 유효한 좌표 범위였다. 원본/기존 결과를 수정하지 않았다.

## 서버 적용 대조

서버 코드는 수정하지 않았다. 기존 `RatingPolicyCasesTest`, `JinjuArrivalClientTest`, `GpsEvidenceTest`를
Java 21/Gradle로 실제 실행해 성공을 확인했다. Jinju 검사는 로컬 HTTP와 저장된 실제 공개 응답을 사용하며
공공 API를 새로 호출하지 않는다. 특히 10/17 진주남중학교의 두 차량 원본이 서버 테스트에 연결되어 있고,
두 후보를 UNCERTAIN으로 유지하며 확인되지 않은 ETA·관측 시각을 채우지 않는 검사가 통과했다.

`StaticSeedApiTests`와 `RatingSyntheticCasesTests`가 Data seed/fixture를 직접 읽는 것도 코드로 확인했다.
다만 이 PC의 Docker Linux engine pipe가 없어 이번 PostgreSQL 통합 검사는 미실행이다.
실제 배포 DB, 모바일 화면·GPS·푸시·잠금/복구 및 전체 QA 통과를 주장하지 않는다.

`DefaultVehiclePositionSource.locate()`는 LIVE이면 null을 반환한다.
따라서 Data 자료와 기존 제한이 서버에 반영되어 있다는 것과 LIVE 남은 정류장/하차 알림이 작동한다는 것은 별개다.
이 기능의 지원 범위·원천 신뢰 근거와 적용은 Backend [MIN-57](https://linear.app/minsdevs/issue/MIN-57),
앱 동작은 [MIN-58](https://linear.app/minsdevs/issue/MIN-58)·[MIN-59](https://linear.app/minsdevs/issue/MIN-59),
전체 검사는 [MIN-68](https://linear.app/minsdevs/issue/MIN-68)의 근거로 판정한다.
이번 수정은 오프라인 분석 입력 검증이며 운영 서버에 이 Python 코드를 이식할 필요는 없다.

## 재현·인계

저장소 루트에서 실행:

```powershell
python -B -m unittest discover -s data -p 'test_*.py'
python -B data/seed_static.py
python -B data/gps_cases.py
python -B data/progress_cases.py
python -B data/rating_policy_cases.py
python -B data/source_identity_audit.py
python -B data/stationary_observation_audit.py
python -B data/temporal_metrics.py --session data/fixtures/min43-20261008-evening --session data/fixtures/min43-20261008-jinju-evening --output docs/data/MIN-43-metrics.json --quota-output docs/data/MIN-43-quota.json
python -B data/handoff_bundle.py
```

Backend 폴더에서 실행:

```powershell
.\gradlew.bat test --tests '*RatingPolicyCasesTest' --tests '*JinjuArrivalClientTest' --tests '*GpsEvidenceTest' --console=plain
```

MIN-37/39 원본 대조와 노트북 실행은 이번 세션에서 해당 Python 함수 및 코드 셀을 직접 호출했다.
코드·문서 변경 후에만 검토를 거쳐 `python -B data/handoff_bundle.py --write`로 manifest를 갱신한다.
수정 전후 개인정보 좌표·개별 시각·비밀값을 추가하지 않았다.
인계 대상은 [MIN-70](https://linear.app/minsdevs/issue/MIN-70). PR·병합 버전·실제 실행 시간은 Linear 결과 댓글로 연결한다.
추가 탑승이나 현준의 휴대폰 조작은 이번 확인에 필요하지 않다.
