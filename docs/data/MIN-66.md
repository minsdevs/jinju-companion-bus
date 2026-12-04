# MIN-66 · 데이터 산출물 재검증

김현준(data) · 2026-10-22

10월에 만든 데이터 산출물을 최신 main에서 처음부터 다시 실행해 같은 결과가 나오는지 확인했습니다. 이 과정에서 좌표 입력 검사를 하나 보완했습니다.

## 재현 결과

| 범위 | 결과 |
| --- | --- |
| MIN-37 API 프로필 | 저장본과 동일 |
| MIN-39 차량 연결 8사례 | 저장본과 동일 |
| MIN-43 측정·호출량 | JSON 2개 변경 없음 |
| MIN-44 seed | 노선 2·정류장 111·경유 121, 두 번 적용해도 ID 동일, FK 오류 0 |
| MIN-48 GPS·NFC | 결과 동일 |
| MIN-52 진행 계산 | 원본 4개·합성 37개 동일 |
| MIN-56 현장 관찰 | 결과 동일 |
| MIN-60 평가 정책 | 손계산 6·경계 20 동일 |
| MIN-63 인계 | manifest 통과 |

## 보완한 내용

`data/concurrent_gps_audit.py`의 거리 계산이 NaN·범위 밖 위도·bool 좌표를 거르지 않던 부분을 고쳤습니다. 이제 좌표 자료형과 위경도 범위를 먼저 검사하고, 잘못된 값은 `INVALID_COORDINATES`로 거부합니다. 회귀 시험 2개를 추가했고, 10/17 동시 관찰 자료의 버스 위치 2,434행은 모두 정상 범위였습니다.

## 서버 테스트 대조

`RatingPolicyCasesTest`, `JinjuArrivalClientTest`, `GpsEvidenceTest`를 실행해 통과를 확인했습니다. `StaticSeedApiTests`와 `RatingSyntheticCasesTests`는 데이터 seed와 fixture를 직접 읽어 검사합니다.

## 결과

데이터 시험 124개, 서버 관련 검사 17개, 인계 manifest 1,184파일이 모두 통과했습니다.

## 재현

```bash
python -B -m unittest discover -s data -p 'test_*.py'
python -B data/seed_static.py
python -B data/gps_cases.py
python -B data/progress_cases.py
python -B data/rating_policy_cases.py
python -B data/source_identity_audit.py
python -B data/stationary_observation_audit.py
python -B data/handoff_bundle.py
cd backend && ./gradlew test --tests '*RatingPolicyCasesTest' --tests '*JinjuArrivalClientTest' --tests '*GpsEvidenceTest'
```
