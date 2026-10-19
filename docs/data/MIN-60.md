# MIN-60 · 최근 평가 가중치·최소 5건 정책 검증

현준/data · 2026-10-16 Asia/Seoul · 현준 요청의 Codex AI 실행

**계산·필터·표시 경계를 검증했고 기존 정책을 유지한다.** `weighted-halflife7-min5-30d-v1`의7일 반감기·최소5건·최근30일(경계 포함)·소수 첫째 자리HALF_UP는 기존 Linear01 Q04/Q33·MIN-53·main 코드/계약의 제품 정책이다. 통계적으로 최적이라는 실측 근거는 없다. 14일/단순 평균은 비교용이며 서버 설정·정책 버전은 바꾸지 않았다.

브랜치는 최신 main `e6a1c79`에서 시작한 `data/MIN-60-rating-policy`다. 선행 MIN-56은 실제1회/전사GPS6건의 부분 근거이며 공개평가 적격이 아니다. 해당 위치 자료를 평가로 변환하지 않았다. 이 실험의 실제 공개평가 관측은0건이며 입력은 모두 합성이다.

## 산출물과 재현

| 파일 | 역할 |
| --- | --- |
| [rating_policy_poc.py](../../data/rating_policy_poc.py) | 밀리초 경과일·가중 평균·반올림과 공개 적격 ledger/5건 표시 경계의 오프라인 참고 구현 |
| [rating_policy_cases.py](../../data/rating_policy_cases.py) | 기존 Backend 손계산6사례를 재사용하고 경계/제외20사례·7/14일 비교 생성 |
| [min60-synthetic.json](../../data/fixtures/min60-synthetic.json) | SYNTHETIC_TEST_ONLY인 고정 ledger 입력·독립 기대값. row의LIVE/CONFIRMED는 필터 시험용 가정 |
| [MIN-60-results.json](MIN-60-results.json) | 계산·제외 결과·손계산 분수·비교 및 Backend 코드/fixture·OpenAPI의UTF-8 LF SHA-256 |
| [test_rating_policy_poc.py](../../data/test_rating_policy_poc.py) | 손계산·필터 분모·중복·시간/표시/반올림·입력 불변·개인 metadata 제외·재생성 검사 |

```powershell
python -B data/rating_policy_cases.py
python -B -m unittest discover -s data -p 'test_*.py'
```

Python3.11.9 표준 라이브러리만 사용한다. Data 재현에는 키·네트워크·DB가 필요 없다. API/DB/Backend/Mobile 코드는 변경하지 않았다. 입출력 ledger는 Data 검증 형식이며 HTTP 요청/DB migration을 새로 정한 것이 아니다.

## 수동 계산과 정책 비교

`경과일 = 경과 밀리초 / 86,400,000`, `w = 2^(-경과일/반감기)`, `점수 = Σ(score×w)/Σw`다. 날짜 일부분을 버리거나 먼저 별점을 반올림하지 않는다. 최근30일 창은 평가 createdAt 기준으로 `[now-30일, now]`이며 미래 평가는 제외한다. 고정 실험 clock은 Backend fixture와 같은 `2026-10-16T09:00:00+09:00`이고 실제 실행시각이 아니다.

| 점수와 경과일의 합성 예 | 단순 평균(비교) | 7일 반감기 | 14일 반감기(비교) |
| --- | --- | --- | --- |
| 점수5·5·1·1·1 / 경과0·0·14·14·28일 | 13/5=2.6 | 169/41≈4.121951 →4.1 | 45/13≈3.461538 →3.5 |
| 점수1·1·5·5·5 / 같은 경과일 | 17/5=3.4 | 77/41≈1.878049 →1.9 | 33/13≈2.538462 →2.5 |

예를 들어 첫 행의7일 가중치는1·1·1/4·1/4·1/16이며 가중합169/16을 가중치합41/16로 나눈다. 14일은1·1·1/2·1/2·1/4다. 두 행은 최근 평가에 더 빠르게 반응하는7일 정책의 민감도를 보여주지만, 실제 승객/차량 품질이나 최적 반감기를 증명하지 않는다. 표본5건은 표시 기준이며 동일 비중의5건·독립성·통계 신뢰도 보장이 아니다.

기존 [Backend 손계산 fixture](../../backend/src/test/resources/rating/weighted-score-cases.json)6개는7일 계산값4.2/4.6/1.2/4.3/5.0/3.9와 일치했다. 이중4개 평가의4.25→4.3은 **계산 함수의 반올림 예**다. 공개 summary는4건이면 score=null/INSUFFICIENT를 유지한다. 8개의 동시각 평가로4.25가 나오는 별도 사례에서 공개4.3을 확인해 Python 기본 ties-to-even 반올림과 혼동하지 않았다.

## 필터와 실패 결과

대상 노선+차량의LIVE·COMPLETED·CONFIRMED·publicEligible=true 평가만 세며, 조건을 어긴 평가는 가중치 분자·분모·공개 건수 모두에서 제외한다. 원천 eligibility를 GPS/거리로 새로 만들어내지 않는다. 실제 ownership·완료 처리·eligibility 결정은 서버 책임이다.

20개 고정 사례는0/4/5건,30일 정확 경계 포함/1마이크로초 초과 제외, 미래 평가 제외, UNCERTAIN/UNMATCHED·취소/진행 중·DEMO·비공개·다른 노선/차량이5번째가 될 수 없음, 같은Ride의 동일 재시도1건·충돌 중복 전체 제외, 잘못된 score, HALF_UP 및7일 비교를 확인했다. 동일 입력은 변경하지 않으며 기타 글/임의 metadata를 출력하지 않는다.

ledger 중복 검사는 저장 행 재생의 일관성 검사다. 실제 POST의 동일 body/다른 body409·동시 요청·소유권·모바일 큐·비행기모드 재시도를 새로 시험한 결과는 아니다. 반감기 비교가 기존 Ride/차량이나 공개 자격을 바꾸지 않는다.

## 실제 검증과 한계·인계

Data 전체77개 unittest(main69+신규8)가 통과했다. Backend 손계산6개·경계20개·정확한 분수·제외 평가 추가 전후 분모/점수 불변·중복 순서 독립·타임존/밀리초·입력/metadata·개별 프로세스2회의 생성 byte 동일을 검사했다. 알려진 로컬 비밀값 미포함과 Diff를 확인한다.

Backend 기존 계산 테스트는 `backend/`에서 `gradlew.bat test --tests io.github.minsdevs.jinjubus.rating.RatingPolicyCasesTest --no-daemon`로 별도 실행해 결과를 아래 실행 기록에 남긴다. 최초 sandbox 실행의 Gradle 캐시 lock 권한 오류와 offline 실행의미캐시 의존성 오류는 계산 실패가 아니다. 실행을 위해 공개 Gradle 배포/의존성을 받았으며 유료 서비스·CI를 만들지 않았다.

서버 전체 DB/HTTP·실제 평가 표본·앱 공개 표시·비행기모드·실제 GPS 자격은 미검증이다. MIN-48/56의 현장 조건과 G1 FAIL_FOR_LIVE를 유지한다.

- **민석/backend MIN-53·61:** 기존 정책 버전 유지, 손계산과 경계 기대값·필터 분모·표시 gate를 전달한다. 현재7일은 제품 초기값이고 통계 검증 완료값이 아니다. 실제 DB/HTTP/앱 재시도와 GPS 자격은 각 기존 이슈에서 검증한다.
- **현준/data MIN-63:** 공식 정책/소스 해시·합성 입력/결과·명령·비교표·실측 부재를 종합 인계에 포함한다. 다른 팀원 회신/승인을 완료 조건으로 요구하지 않는다.

### Backend 계산 테스트 실행 기록

2026-10-16 Codex AI가 위 기존 테스트를 실행해 **BUILD SUCCESSFUL, JUnit1개·내부 손계산6사례 일치, 실패/오류/skip0**을 확인했다. XML은 `backend/build/test-results/test/TEST-io.github.minsdevs.jinjubus.rating.RatingPolicyCasesTest.xml`이다. Gradle 배포9.7.1·기존 의존성 다운로드 후44초 실행 결과이며 Backend 소스/계약 변경은 없다. 이 테스트는 계산 함수만 검사하며 서버 전체 DB/HTTP/실기기 성공을 뜻하지 않는다.
