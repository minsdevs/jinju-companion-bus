# MIN-37 · 공공 버스 API 확인

김현준(data) · 2026-10-07

국토교통부 TAGO 버스 API 네 종류를 실제 인증키로 호출해 진주시 데이터가 앱에 쓸 수 있는 형태로 오는지 확인했습니다.

## 계정과 호출 한도

공공데이터포털에서 네 서비스 모두 개발계정 승인을 받았습니다. 활용기간은 2026-10-07~2028-10-07, 상세기능별 일일 호출 한도는 10,000회입니다.

| 서비스 | 데이터 번호 | 쓰는 기능 |
| --- | --- | --- |
| 버스노선정보 | [15098529](https://www.data.go.kr/data/15098529/openapi.do) | 노선 검색, 노선별 경유 정류소 |
| 버스정류소정보 | [15098534](https://www.data.go.kr/data/15098534/openapi.do) | 좌표 주변 정류소 |
| 버스도착정보 | [15098530](https://www.data.go.kr/data/15098530/openapi.do) | 정류소별 도착 예정 |
| 버스위치정보 | [15098533](https://www.data.go.kr/data/15098533/openapi.do) | 노선별 차량 위치 |

## 수집 결과

| 조회 | 결과 |
| --- | --- |
| 도시코드 | 138개 도시 중 진주시 `cityCode=38030` |
| 노선 검색 | `routeNo=1` 검색 170건 |
| 110번 양방향 | 정류소 14개·15개, 방향별 차량 1대 |
| 120번 | 정류소 46개, 차량 6대 |
| 진주시청 도착 | 20행, 120번 도착 포함 |
| 재검증(16:46) | 정상 조회 5회 모두 정상 응답 |

응답은 인증키를 지운 뒤 `data/fixtures/min37-*.json`에 저장했고, 행 수·자료형·누락·중복은 [프로필](MIN-37-profile.json)에 정리했습니다.

## 필드 정리

| 필드 | 뜻 |
| --- | --- |
| `routeid`, `nodeid` | 노선·정류소 원천 ID |
| `nodeno` | 표시용 정류소 번호(`02088`처럼 앞자리 0 유지) |
| `routeno` | 표시용 노선 번호(`300-1` 같은 값 포함) |
| `vehicleno` | 위치 응답의 차량 번호판 |
| `nodeord` | 노선 안 정류소 순서 |
| `gpslati`, `gpslong` | 정류소 좌표(WGS84) |
| `arrtime` | 도착까지 남은 시간(초) |
| `arrprevstationcnt` | 도착까지 남은 정류소 수 |

위치 응답 8행은 모두 노선 경유 정류소의 `(nodeid, nodeord)`와 하나씩 맞았습니다. 같은 정류소에 차량 두 대가 동시에 있는 경우도 확인해, 서버가 같은 순서의 차량을 따로 다루도록 설계에 반영했습니다.

## 도구와 재현

Python 3.11 표준 라이브러리만 씁니다. 인증키는 저장소 밖 `.env`의 `TAGO_SERVICE_KEY`에 둡니다.

```bash
python -B data/tago_probe.py cities --output data/fixtures/recheck-cities.json
python -B data/tago_probe.py route-stops --param cityCode=38030 --param routeId=JJB381012010 --output data/fixtures/recheck-stops.json
python -B data/tago_probe.py location --param cityCode=38030 --param routeId=JJB381012010 --output data/fixtures/recheck-location.json
python -B data/tago_probe.py arrival --param cityCode=38030 --param nodeId=JJB381235006 --output data/fixtures/recheck-arrival.json
python -B data/profile_fixtures.py
python -B -m unittest discover -s data -p test_tago_probe.py -v
```

수집 도구 시험 10개가 통과합니다(키 제거, 오류 응답 판정, 리다이렉트 차단, 덮어쓰기 방지 등).

## 다음 작업으로 넘긴 내용

- MIN-39: 110·120번 위치·도착 원본으로 차량 연결 확인
- MIN-40: 필드 사전을 DB·API 설계에 반영
- MIN-43: 호출 한도와 갱신 간격 측정
