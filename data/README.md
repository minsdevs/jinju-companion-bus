# Data 작업 안내

담당은 현준(`data`)입니다. 작업 범위·담당·완료 조건·상태는 최신 Linear 이슈를 따릅니다.

## Markdown 기록 규칙

Data 작업 결과는 코드와 같은 저장소에 Markdown으로 남깁니다. 현준과 작업을 수행하는 AI 모두 이 규칙을 따릅니다. 코드 변경이 없는 조사·검증 작업도 포함합니다.

기록 위치는 다음 중 하나를 사용합니다.

- `data/<이슈 ID>.md` — 예: `data/MIN-44.md`
- `data/docs/<이슈 ID>.md` — data 안에 별도 docs 폴더를 만들어 정리해도 됩니다.
- `docs/data/<이슈 ID>.md` — 기존 공통 docs 아래의 Data 문서 폴더도 계속 사용해도 됩니다.

같은 이슈의 기록이 있으면 해당 파일을 갱신합니다. 위치를 맞추려고 기존 파일을 옮기거나 같은 내용을 중복 작성할 필요는 없습니다. 선택한 기록 경로를 이 안내와 Linear·PR에서 연결합니다.

각 기록에는 다음 내용을 담습니다.

- 실제 작업자·Part·이슈 ID·작업 날짜(Asia/Seoul)
- 수행 내용과 변경한 코드·샘플·산출물 경로
- 원천 자료와 재현에 필요한 실행 명령·환경
- 실제 실행한 검증과 결과, 실패한 항목
- 미실행·미검증 항목, 데이터 한계와 남은 문제
- 다음 Part에 넘길 내용과 관련 Linear·Branch·PR 링크(생성 시)

계획·가정·Mock·오프라인 검증·실제 API 응답·실차 검증을 구분합니다. API 키·토큰·비밀번호·개인 이동 경로는 기록하지 않습니다. 코드·샘플 변경과 관련 기록을 같은 PR에 포함하고, Linear·PR에서 Markdown 경로를 연결합니다.

## 기존 기록

- [MIN-66 · 10/22 기존 Data 재검증·좌표 입력 오류 수정](../docs/data/MIN-66.md) — 기존 결과 재현, 서버 관련 단위 검사와 미실행 범위 구분.

- [MIN-74 · 중간발표용 2주차 Data 요약](../docs/data/MIN-74.md) — 10/16까지 결과와 10/17 이후 보완을 구분.

- [MIN-48 · 10/17 동시 복수 버스·GPS 최종 검증과 인계](../docs/data/MIN-48.md) — [실측 파생 결과·수집 공백](../docs/data/MIN-48-concurrent-results.json). Data 조사 완료 범위이며 LIVE 자동확정/운영수치 승인이 아니다.

기존 검증 문서는 `docs/data/`에 보존하고 아래에서 연결합니다. 이후 작업도 위 허용 위치 중 하나에 작성하며, 기존 문서의 내용을 통째로 복제하지 않고 필요한 근거를 링크합니다.

- [MIN-37 · 원천 API 조사·검증](../docs/data/MIN-37.md)
- [MIN-39 · 차량 식별·도착 매칭 검증](../docs/data/MIN-39.md)
- [MIN-43 · 시간 특성·호출 예산 검증](../docs/data/MIN-43.md)
- [MIN-44 · 정적 노선·정류장 정규화와 반복 seed](../docs/data/MIN-44.md)
- [MIN-48 · GPS/NFC 조사 결론·실측/합성 구분·LIVE 확정 보류](../docs/data/MIN-48.md)
- [MIN-52 · 차량 후보·정류장 진행 계산과 실패 재생](../docs/data/MIN-52.md)
- [MIN-56 · 130번 양방향2회·GPS12건·원천 대조와 지원 한계](../docs/data/MIN-56.md)
- [MIN-56 · 별도20분 정류장 관찰10건·후보 대응/누락/불확실 재현](../docs/data/MIN-56-stationary-results.json) — `python -B data/stationary_observation_audit.py`; 부분 번호판·분 단위 보고이며 앱 탑승 확정이 아닙니다.
- [MIN-60 · 최근 평가 가중치·최소 5건 정책 검증](../docs/data/MIN-60.md)
- [MIN-63 · 10/16 Data 종합 인계·지원 제한·무결성 검사](../docs/data/MIN-63.md)

MIN-44 저장 원본을 오프라인에서 재현하려면 저장소 루트에서 `python -B data/seed_static.py`를 실행합니다. Backend용 최소 정적 seed는 `data/seeds/min44/`, Mobile용 DEMO 목적지 목록은 `data/fixtures/min44-destinations.json`입니다. 서버 DB 적용·LIVE 차량 연결은 별도 담당 검증이며 위 기록에서 범위와 실행법을 확인합니다.
