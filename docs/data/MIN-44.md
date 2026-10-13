# MIN-44 · 정적 노선·정류장 정규화와 반복 seed

실제 작업자 현준/data · 실행 주체 현준 요청의 Codex AI · 작업일 2026-10-13 Asia/Seoul · 예정일 10/12의 미완료 작업을 진행했다.

**결과: Jinju 110/0·120/0의 정적 seed와 양방향 목적지 fixture를 작성하고 로컬 검증했다.** 노선 2개·정류장 111개·방문 항목 121개를 두 번 적용해 모든 행과 ID가 같았고 고아 FK는 0건이다. 이는 저장된 정적 원본의 재현·인계 결과다. G1 `FAIL_FOR_LIVE`, 원천 관측시각/ETA 단위 미확인, 실차 검증 미실행은 그대로다.

작업 기준은 [MIN-44](https://linear.app/minsdevs/issue/MIN-44), 최신 Linear 00/01·MIN-32, 완료된 MIN-40/43이다. 시작 main은 `8846ea7`, 브랜치는 `data/MIN-44-static-seed`다. `git merge-base --is-ancestor origin/main HEAD` 종료 0을 확인했다. OpenAPI `1.0.0`과 기존 V1 migration의 정적 세 테이블을 읽었다. 변경은 `data/`, `docs/data/`에 한정한다. 다른 Part의 코드·schema·API 계약은 변경하지 않았다.

## 넘기는 파일

| 대상 | 파일 | 용도 |
| --- | --- | --- |
| Backend · 민석 | [static-seed.json](../../data/seeds/min44/static-seed.json) | 원형 정보와 provider 범위를 보존한 최소 정적 테이블 및 provenance |
| Backend · 민석 | [upsert-static.sql](../../data/seeds/min44/upsert-static.sql) | 기존 MIN-40 PostgreSQL 테이블용 upsert 인계안. PostgreSQL에서는 미실행 |
| Data/Backend | [static_normalization.py](../../data/static_normalization.py), [seed_static.py](../../data/seed_static.py) | 정규화·검사, 로컬 반복 적용, 새 저장 원본 선택, 산출물 재생성 |
| Mobile · 희원 | [min44-destinations.json](../../data/fixtures/min44-destinations.json) | OpenAPI RouteStops 형태의 양방향 목록 4개. 실제 정적 원본에서 파생했지만 payload는 명시적 DEMO |
| Data/Platform | [min44-synthetic.json](../../data/fixtures/min44-synthetic.json), [test_static_seed.py](../../data/test_static_seed.py) | 동일 정류장 재방문·누락·중복·역순·회차/방향 분리 등 합성 및 원본 회귀 검사 |
| 모두 | [MIN-44-validation.json](MIN-44-validation.json) | 원본 프로필과 1·2회 seed 건수·ID·FK 검증 결과 |

## 원본·선정 범위·버전

추가 공공 API 요청은 **0회**다. MIN-39의 sanitized 원본을 재사용했다. 작업일을 원본 조회일처럼 바꾸지 않았다. 아래 시각은 원본 `fetchedAt`이며 정류장 실제 변경/관측시각이 아니다.

| 원본 | 조회시각(UTC) | 사용 범위 |
| --- | --- | --- |
| `min39-jinju-routes.json` | 2026-10-07T08:16:27.782006+00:00 | 전체 수신 207행 중 정확한 `(routeNo,suptNo)` 110/0·120/0 메타데이터 |
| `min39-jinju-stops-110-0.json` | 2026-10-07T08:16:44.807011+00:00 | 29행: 방향1 14행, 방향2 15행 |
| `min39-jinju-stops-120-0.json` | 2026-10-07T08:16:45.024608+00:00 | 92행: 방향1·2 각각 46행 |

각 파일의 조회시각·endpoint·비밀 제외 파라미터·UTF-8 LF 정규화 SHA-256은 seed의 `provenance`에 기록했다. 정적 테이블 버전은 `tablesSha256`으로 식별하며 canonical JSON(키 정렬, 공백 제외, UTF-8)의 해시다. 원본 해시는 같은 줄바꿈 정규화 방식으로 별도 기록한다. seed 생성 시각을 원천시각으로 새로 만들지 않는다.

Jinju는 정류장에 원형 방향 `drct`와 방향별 순서 `sqno`가 있어 선정했다. TAGO 자료는 [MIN-37](MIN-37.md)·[MIN-39](MIN-39.md)에 유지하며 이번 seed에 합치지 않았다. TAGO/Jinju 정류소·차량 ID 대응을 추정하지 않는다. 110의 `suptNo=1`은 다른 키이며 이번 범위에서 제외했다. 이 두 노선 전체의 현재 운행 상태·진주시 전체 지원·최신 노선 변경 여부를 보장하지 않는다.

## 식별자·좌표·방향 규칙

| 모델 | 정규화 키/규칙 | 보존 이유 |
| --- | --- | --- |
| route | `JINJU:route:{routeNo}:{suptNo}` | 공급자와 보조 노선 구분. 예: `JINJU:route:120:0` |
| stop | `JINJU:stop:{bstaSrvcId}` | 이름으로 합치지 않음. 숫자형 원천 ID는 수신 표현의 문자열로 보존, 기존 문자열의 앞자리0 유지 |
| route_stop | `(route_source_id, drct, sqno)` | 같은 정류장 재등장 시 다른 방문 항목. 기존 DB UNIQUE와 대응 |
| direction | 원형 `drct`의 `"1"`, `"2"` 유지 | 0/1로 바꾸거나 `drctNm`과 연결하지 않음. 표시 label은 null |
| sequence | 원형 양의 정수 `sqno` 유지 | 방향별 1부터 연속. 중복·누락·역순 입력은 거부하며 자동 정렬/재번호로 숨기지 않음 |
| coordinates | `lttd→latitude`, `lgtd→longitude` | 둘 다 unknown이면 null. 한쪽 누락·NaN·무한대·잘못된 타입/범위는 거부. 좌표를 0으로 채우지 않음 |

키 구성 요소의 구분 문자는 percent-encoding해 조합 충돌을 막는다. 원천 ID와 이 키는 API의 `routeId/stopId/routeStopId`가 아니다. 실제 서버 ID는 Backend DB identity가 발급하고 앱은 불투명 문자열로 소비한다. route의 display name은 새로 추정하지 않고 null로 삽입하며, 갱신할 때 기존 Backend name을 지우지 않는다.

정적 seed의 `sourceMode=LIVE`는 실제 API 원본에서 왔다는 뜻이며 실시간 차량 지원 승인이 아니다. `usage=STATIC_PREPARATION_ONLY`, `observedAt=null`, freshness `UNKNOWN`, `liveRideConfirmationAllowed=false`를 포함한다. 이를 이유로 서버의 LIVE adapter/설정을 켜지 않는다. [MIN-43 정책](MIN-43-policy.json)은 변경하지 않았다.

Mobile fixture는 실제 정적 이름/좌표를 복사한 **DERIVED_DEMO_FIXTURE**다. payload sourceMode는 DEMO이고 모든 ID는 `DEMO:MIN44:...` 범위다. 이 fixture ID를 실제 서버 요청에 보내지 않는다. 방향1/2 대응은 정적 원형 코드에만 한정하며 현재 버스 도착 방향과의 결합은 MIN-52 범위다.

## 실제 품질 확인

| 검사 | 실제 결과 | 해석 |
| --- | --- | --- |
| 선정 노선·정류장·방문 항목 | 2 / 111 / 121 | 두 노선이 공유하는 정류장은 ID로 한 번 저장 |
| 노선+방향 그룹 | 4 | 110/120 각각 방향1·2를 분리 |
| 고아 route_stop | 0/121 | 정규화 FK와 SQLite FK를 함께 확인 |
| 좌표 빈 정류장 | 0/111 | 값의 존재/범위 검사이며 현장 GPS 정확도 증거는 아님 |
| 동일 이름·다른 ID 그룹 | 50 | 이름 join을 하지 않아 구별 유지 |
| 같은 노선·방향 내 동일 stop 재등장 | 실제 원본 0그룹 | 재방문 허용/목적지 선택은 명시적 합성 fixture로 검사 |
| 같은 seed 두 번 | 각 2 / 111 / 121, 행·ID 모두 동일 | 중복 생성 없음, FK 오류 0 |

실제 120번의 `35005`와 `35006`은 같은 이름이지만 다른 좌표·ID이고 서로 다른 방향에 등장한다. 둘을 같은 정류장으로 합치지 않고, 탑승 방문 항목 이후의 **같은 노선·방향** 목록에 반대편 방문 항목이 섞이지 않는 것을 확인했다. 도로 geometry·현장 관찰로 위치 정확도를 확인한 것은 아니다.

합성 fixture는 sourceMode DEMO, `SYNTHETIC_TEST_ONLY_NOT_API_RESPONSE`로 명시했다. 방향1에서 `0001→0002→0001`, 방향2에서 `0002→0003`을 만든다. 동일 stopId의 첫 방문과 세 번째 방문은 routeStopId가 다르며 첫 방문 이후 목적지에 세 번째 방문이 남는다. 다른 방향은 제외하고 마지막 방문 이후에는 빈 목록이다. 이를 실제 관찰한 순환/회차 노선이라고 기록하지 않는다.

## 반복 실행·조회 예시

저장소 루트, Python 표준 라이브러리만 사용한다. 실행 환경은 Python 3.11.9 / SQLite 3.45.1이다. 기본 명령은 키·네트워크 없이 메모리 SQLite에 두 번 적용해 검증하고 종료한다. 파일 DB나 서버 DB에는 연결하지 않는다.

```powershell
python -B data/seed_static.py
python -B -m unittest discover -s data -p 'test_*.py'
```

인계 파일을 재생성하려면 다음을 실행한다. 이미 저장된 파생 산출물만 다시 쓰며 원본 응답은 수정하지 않는다.

```powershell
python -B data/seed_static.py --output-dir data/seeds/min44 --fixture-output data/fixtures/min44-destinations.json --report docs/data/MIN-44-validation.json
```

나중에 새 sanitized 원본을 확보하면 원본을 덮어쓰지 않고 `--routes <새 노선 목록 JSON> --stops <새 노선 정류장 JSON> --stops <다른 노선 정류장 JSON>`으로 선택할 수 있다. 새 입력은 동일한 성공코드/식별자/순서/FK/좌표 검사를 통과해야 한다. 입력 endpoint에 query·credential이 있으면 인계를 거부하며 provenance에는 승인된 endpoint와 whitelisted 파라미터만 남긴다.

Backend 적용 후의 조회 예시다. 아직 이 서버 DB 쿼리를 실행했다는 뜻은 아니다. 아래의 `:boarding_id`는 seed 결과의 실제 DB route_stop.id를 사용한다.

```sql
SELECT id, source_route_id FROM jinjubus.route
WHERE source_mode='LIVE' AND source_route_id='JINJU:route:120:0';

SELECT rs.id AS route_stop_id, rs.direction, rs.stop_sequence,
       s.id AS stop_id, s.source_stop_id, s.name, s.latitude, s.longitude
FROM jinjubus.route_stop rs
JOIN jinjubus.route r ON r.id=rs.route_id
JOIN jinjubus.stop s ON s.id=rs.stop_id
WHERE r.source_mode='LIVE' AND r.source_route_id='JINJU:route:120:0'
  AND rs.direction='1'
ORDER BY rs.stop_sequence;

SELECT later.id, later.stop_sequence, later.stop_id
FROM jinjubus.route_stop boarding
JOIN jinjubus.route_stop later ON later.route_id=boarding.route_id
  AND later.direction=boarding.direction
  AND later.stop_sequence>boarding.stop_sequence
WHERE boarding.id=:boarding_id
ORDER BY later.stop_sequence;
```

기존 MIN-40 FK/UNIQUE에 맞춰 source 키로 route/stop을 upsert하고, 생성된 DB ID를 조회해 route_stop을 삽입한다. 같은 입력은 기존 ID를 사용한다. 이름/좌표 갱신은 가능하지만 기존 방문 항목의 stop을 바꾸거나 기존 방문 항목이 사라지면 거부한다. 저장된 Ride 의미를 바꾸는 퇴역/마이그레이션 정책은 민석이 기존 MIN-45/57에서 정해야 하며 자동 DELETE나 ID 재사용은 하지 않는다. PostgreSQL 문법의 근거는 공식 [INSERT/ON CONFLICT](https://www.postgresql.org/docs/17/sql-insert.html), [DO](https://www.postgresql.org/docs/17/sql-do.html)다. 문서 대조는 실행 검증을 대신하지 않는다.

## 실행 결과·한계·인계

파생 산출물 4개를 재생성해 byte 단위 동일성을 확인하고, 원본의 121개 occurrence·111개 이름/좌표 레코드를 별도로 대조했다. 설치되어 있던 PyYAML 6.0.2로 실제 OpenAPI 파일을 읽어 Mobile payload 4개의 필수/허용 필드·sourceMode·ID/sequence·좌표 범위를 대조했다. 이는 전체 JSON Schema validator나 앱 실행 검사가 아니다. 추가 패키지는 설치하지 않았다.

10/13 Codex AI가 전체 Data **61개 검사**와 seed 반복 적용·파생 산출물 재생성 동일성을 확인했다. 실제 원본 회귀 검사는 2/111/121, 같은 이름의 다른 정류장, 양방향 이후 목록을 대조한다. 합성 검사는 앞자리0, 동일 stop 반복, 누락/빈값/중복/역순/시퀀스 간격, 다른 provider/mode, 좌표 쌍/범위, API 실패코드, 유효하지 않은 FK, 기존 occurrence 변경 거부, SQL 문자열 escaping, DEMO 명시와 새 원본 경로를 확인한다. 빈 목록/입력 오류/실패코드는 합성 검사이며 오늘 API를 다시 호출해 유도한 결과가 아니다.

PostgreSQL CLI는 없고 Docker CLI는 있지만 Docker Desktop Linux engine 연결이 실패했다(`dockerDesktopLinuxEngine` pipe 없음). 따라서 **실제 PostgreSQL/서버 DB 적용·서버 API·staging·앱 화면·실차·GPS 검사는 미실행**이다. 이 이슈의 지침대로 로컬 SQLite 검증만 표시한다. Backend test/migration이나 서버 코드를 수정하지 않았으며 서버에 적용하는 작업은 민석에게 넘긴다. 이 PC의 Docker 실패를 운영 장애로 일반화하지 않는다.

확인 순서: `python -B data/seed_static.py`로 1·2회 건수/ID/FK 확인 → `MIN-44-validation.json`의 50개 동명 ID 그룹 확인 → Mobile fixture에서 120번 방향1/2의 시청 ID 대조 → 합성 재방문 시험 실행. 사람/팀원의 별도 승인·대조·회신은 MIN-44 완료 조건으로 추가하지 않는다. 실제 수행한 검사의 실행 주체를 Codex AI로 명시한다.

민석에게는 기존 MIN-45에 seed/정규화 함수/SQL/실제 DB ID 조회 예시·적용 미검증을, 희원에게는 MIN-46에 4개 DEMO 목록/방향·목적지 occurrence 규칙을 전달한다. MIN-52에는 동일한 source 키·방향/순서와 반복 방문 시험을 연결한다. PostgreSQL 통합 실행과 실제 API 응답 검증은 Backend 담당 범위이며 Data가 대신 완료했다고 표시하지 않는다. PR/main 반영·검증 결과와 인계는 Linear MIN-44에서 추적한다.
