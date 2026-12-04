# MIN-60 · 최근 평가 가중치와 5건 공개 기준

김현준(data) · 2026-10-16

차량 평점 공식 `weighted-halflife7-min5-30d-v1`을 계산 예와 경계 사례로 검사하고, 그대로 쓰기로 했습니다.

## 정책

| 항목 | 값 |
| --- | --- |
| 가중치 | 7일 반감기 `w = 2^(-경과일/7)` |
| 점수 | `Σ(점수 × w) / Σw`, 소수 첫째 자리 반올림(HALF_UP) |
| 기간 | 최근 30일(경계 포함) |
| 공개 기준 | 평가 5건 이상 |
| 집계 대상 | 하차 완료(COMPLETED)이고 차량이 확정(CONFIRMED)된 이용의 평가 |

## 계산 예

| 점수 / 경과일 | 단순 평균 | 7일 반감기 | 14일 반감기 |
| --- | --- | --- | --- |
| 5·5·1·1·1 / 0·0·14·14·28일 | 2.6 | 4.1 | 3.5 |
| 1·1·5·5·5 / 같은 경과일 | 3.4 | 1.9 | 2.5 |

7일 반감기는 최근 평가를 빠르게 반영합니다. 최근 일주일 동안 친절했던 차량은 오래된 낮은 점수에 덜 끌려 내려갑니다.

## 검사

- 서버 손계산 사례 6개(4.2, 4.6, 1.2, 4.3, 5.0, 3.9)와 일치
- 경계 20개: 0·4·5건, 30일 경계와 1마이크로초 초과, 미래 평가, 확정되지 않은 차량, 취소·진행 중 이용, 다른 노선·차량, 같은 이용의 재전송, 잘못된 점수, 반올림
- 같은 이용의 평가는 처음 1건만 세고, 충돌하는 중복은 집계에서 뺍니다.

| 파일 | 용도 |
| --- | --- |
| [rating_policy_poc.py](../../data/rating_policy_poc.py) | 가중 평균·필터·표시 기준 참고 구현 |
| [rating_policy_cases.py](../../data/rating_policy_cases.py) | 손계산·경계 사례 생성 |
| [min60-synthetic.json](../../data/fixtures/min60-synthetic.json) | 고정 입력과 기대값 |
| [MIN-60-results.json](MIN-60-results.json) | 계산·제외 결과 |

```bash
python -B data/rating_policy_cases.py
python -B -m unittest discover -s data -p 'test_*.py'
cd backend && ./gradlew test --tests io.github.minsdevs.jinjubus.rating.RatingPolicyCasesTest
```

데이터 시험 77개와 서버 `RatingPolicyCasesTest`가 통과합니다. 서버의 `RatingSyntheticCasesTests`는 같은 경계 20사례를 실제 DB에 넣어 공개 요약과 비교합니다.
