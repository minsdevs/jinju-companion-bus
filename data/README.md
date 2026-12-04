# Data

공공 버스 API를 조사·검증하고, 서버가 쓰는 노선·정류장 데이터를 만드는 영역입니다. 담당은 김현준입니다.

## 검증 기록

| 이슈 | 기록 | 내용 |
| --- | --- | --- |
| MIN-37 | [공공 버스 API 확인](../docs/data/MIN-37.md) | TAGO 4개 서비스 승인, 필드 사전, 수집 도구 |
| MIN-39 | [도착 정보와 차량 연결](../docs/data/MIN-39.md) | 진주시 API 차량 번호(`vhno`)로 도착·위치 연결 |
| MIN-43 | [갱신 간격·호출량](../docs/data/MIN-43.md) | 응답 속도, 갱신 비율, 하루 호출량 계산 |
| MIN-44 | [노선·정류장 seed](../docs/data/MIN-44.md) | 정규화 규칙, 반복 적용 가능한 seed |
| MIN-48 | [GPS 보조 확인과 NFC](../docs/data/MIN-48.md) | GPS 확인 규칙, 동시 정차 관찰, NFC 조건 |
| MIN-52 | [남은 정류장 계산](../docs/data/MIN-52.md) | 차량 후보·경유 순서 규칙, 실패 상황 재생 |
| MIN-56 | [실제 노선 관찰](../docs/data/MIN-56.md) | 130번 탑승 2회·GPS 12건, 정류장 관찰 |
| MIN-57 | [실시간 도착 시간 매핑](../docs/data/MIN-57-live-eta.md) | `resdlTime`(초)·`timestamp` 매핑 근거 |
| MIN-60 | [평가 가중치와 5건 기준](../docs/data/MIN-60.md) | 7일 반감기 평점 공식 검사 |
| MIN-63 | [종합 인계](../docs/data/MIN-63.md) | 원본·코드·결과·재현 명령 묶음 |
| MIN-66 | [재검증](../docs/data/MIN-66.md) | 최신 main에서 전체 재현, 좌표 검사 보완 |
| MIN-74 | [중간발표 요약](../docs/data/MIN-74.md) | 10/16까지의 데이터 결과 |

12/4 최종 시연 빌드에서는 진주시 노선 207개 계통·정류장 1,985곳 데이터와 TAGO 정류소 연결(1,985/1,985 일치)을 추가했습니다. 내용은 [최종 시연 빌드 변경 정리](../docs/live-demo-changes.md)에 있습니다.

## 폴더

| 경로 | 내용 |
| --- | --- |
| `*_probe.py` | TAGO·진주시 API 1회 호출 도구(인증키 제거 후 저장) |
| `*_poc.py`, `*_cases.py`, `*_audit.py` | 차량 연결·진행 계산·GPS·평가 정책 검증 코드 |
| `seed_static.py`, `static_normalization.py` | 노선·정류장 정규화와 seed 생성 |
| `seeds/min44/` | 서버용 seed(JSON·SQL) |
| `fixtures/` | 인증키를 지운 API 응답과 합성 시험 입력 |
| `test_*.py` | 데이터 시험 |
| `MIN-37-inspect.ipynb`, `MIN-43-inspect.ipynb` | 결과 확인용 노트북 |

## 실행

Python 3.11 이상, 표준 라이브러리만 씁니다. 저장소 루트에서 실행합니다.

```bash
python -B -m unittest discover -s data -p 'test_*.py'   # 데이터 시험
python -B data/seed_static.py                           # seed 두 번 적용 검사
python -B data/handoff_bundle.py                        # 인계 파일 무결성 검사
```

실제 API를 호출할 때는 저장소 밖 `.env`에 `TAGO_SERVICE_KEY`(또는 `JINJU_SERVICE_KEY`)를 넣습니다. 인증키와 개인 위치 기록은 저장소에 올리지 않습니다.

## 기록 규칙

데이터 작업 결과는 `docs/data/<이슈 ID>.md`에 남기고 이 표에 연결합니다. 기록에는 작업자·날짜, 한 일과 산출물 경로, 재현 명령, 실행한 검사와 결과를 적습니다.
