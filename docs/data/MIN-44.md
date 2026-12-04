# MIN-44 · 노선·정류장 정규화와 반복 seed

김현준(data) · 2026-10-13

진주시 버스정보 API 원본으로 노선·정류장 seed를 만들고, 서버 DB에 여러 번 넣어도 같은 결과가 나오게 했습니다. 처음 범위는 110/0·120/0 두 노선이었고, 12/4 최종 시연 빌드에서 진주시 노선 207개 계통·정류장 1,985곳으로 넓혔습니다(MIN-83).

## 산출물

| 파일 | 용도 |
| --- | --- |
| [static-seed.json](../../data/seeds/min44/static-seed.json) | 정규화한 노선·정류장·경유 정보와 원본 출처 |
| [upsert-static.sql](../../data/seeds/min44/upsert-static.sql) | 서버 PostgreSQL에 넣는 upsert SQL |
| [static_normalization.py](../../data/static_normalization.py), [seed_static.py](../../data/seed_static.py) | 정규화·검사·반복 적용·산출물 재생성 |
| [min44-destinations.json](../../data/fixtures/min44-destinations.json) | 앱 목적지 선택 화면용 양방향 목록 4개 |
| [min44-synthetic.json](../../data/fixtures/min44-synthetic.json), [test_static_seed.py](../../data/test_static_seed.py) | 재방문·누락·역순 같은 경계 상황 시험 |
| [MIN-44-validation.json](MIN-44-validation.json) | 1·2회 적용 결과와 ID·FK 검사 |

## 원본

MIN-39에서 저장한 진주시 응답을 다시 썼습니다(추가 API 호출 없음).

| 원본 | 사용 범위 |
| --- | --- |
| `min39-jinju-routes.json` | 노선 207행 중 110/0·120/0 |
| `min39-jinju-stops-110-0.json` | 29행(방향 1: 14, 방향 2: 15) |
| `min39-jinju-stops-120-0.json` | 92행(방향별 46) |

## 식별 규칙

| 대상 | 키 | 이유 |
| --- | --- | --- |
| 노선 | `JINJU:route:{routeNo}:{suptNo}` | 같은 번호의 다른 계통 구분 |
| 정류장 | `JINJU:stop:{bstaSrvcId}` | 이름이 같아도 ID로 구분 |
| 경유 항목 | `(노선, drct, sqno)` | 같은 정류장을 두 번 지나는 노선도 각각 저장 |
| 좌표 | `lttd → latitude`, `lgtd → longitude` | 값이 없으면 0이 아니라 null |

서버 DB의 ID는 서버가 따로 발급하고, 앱은 그 ID만 씁니다.

## 검사 결과

| 검사 | 결과 |
| --- | --- |
| 노선 / 정류장 / 경유 항목 | 2 / 111 / 121 |
| 노선·방향 그룹 | 4 |
| 끊긴 참조(FK) | 0 |
| 좌표 없는 정류장 | 0 |
| 이름은 같고 ID가 다른 정류장 | 50그룹, 모두 구분 유지 |
| 같은 seed 두 번 적용 | 행과 ID 모두 동일 |

120번의 진주시청 35005와 35006은 이름이 같지만 길 양쪽의 다른 정류장입니다. 두 정류장을 따로 저장하고, 한쪽에서 탔을 때 반대편 방향 정류장이 목적지 목록에 섞이지 않는 것을 확인했습니다. 서버는 이 seed를 DB에 적용해 `StaticSeedApiTests`로 같은 내용을 검사합니다.

## 재현

```bash
python -B data/seed_static.py
python -B -m unittest discover -s data -p 'test_*.py'
python -B data/seed_static.py --output-dir data/seeds/min44 --fixture-output data/fixtures/min44-destinations.json --report docs/data/MIN-44-validation.json
```

첫 명령은 메모리 SQLite에 seed를 두 번 넣어 검사합니다. 10/13 기준 데이터 시험 61개가 통과했습니다.
