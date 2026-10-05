# Linear 작업 흐름

## 원본 데이터

Linear는 작업 목적·담당·완료 조건·Dependency·진행 상태의 원본입니다. GitHub Issues에 같은 개발 작업을 복제하지 않습니다. 저장소의 월간 일정은 Linear에서 가져온 요약이므로 실제 작업 전에 최신 이슈를 확인합니다.

- 프로젝트: [진주동행버스(전공종합설계PBL)](https://linear.app/minsdevs/project/진주동행버스전공종합설계pbl-af5971f02755)
- 팀: Mins
- 이슈 ID: MIN-*
- Part ID: backend, data, mobile, platform

## 오늘 할 이슈 찾기

AI는 사용자의 이름과 Part를 확인한 뒤 프로젝트에서 해당 사람의 미완료 이슈를 조회합니다.

1. 이름·Part와 Assignee 또는 Part 라벨이 일치하는지 확인합니다.
2. 사용자가 이슈 ID를 주지 않았다면 오늘 날짜·이슈 기간·미완료 상태를 확인합니다. 지난 날짜의 미완료 이슈도 누락하지 않습니다.
3. Priority, Dependency, Blocked By 설명을 읽고 현재 시작할 수 있는 이슈 하나를 선택합니다.
4. 이슈 본문, Acceptance Criteria, Test Method, Expected Files와 연결된 선행 이슈를 끝까지 읽습니다.
5. 맞는 이슈가 없거나 서로 충돌하면 후보와 근거를 알립니다. 다른 담당자의 이슈를 대신 선택하거나 완료 상태를 추측하지 않습니다.

2026-10-06 현재 Mins의 상태 이름은 Backlog, Todo, In Progress, In Review, Done, Canceled, Duplicate입니다. Blocked 상태는 없으므로 새로 만들지 않습니다. 진행을 막는 조건은 이슈의 Dependency와 설명에 남깁니다. 작업할 때 상태 목록이 바뀌었는지 필요에 따라 다시 확인합니다.

## 담당과 Part

| Part | 담당 |
| --- | --- |
| backend | 민석 |
| data | 현준 |
| mobile | 희원 |
| platform | 석환 |
| Shared | 둘 이상의 Part가 참여. 이슈 본문에 참여 Part와 조율 담당자를 명시 |

Assignee가 등록되지 않은 경우 임의 계정에 배정하지 않습니다. Part 라벨과 명시된 담당을 함께 확인하고, 계정이나 책임이 모호하면 기존 이슈에서 확인합니다.

## Dependency와 다른 Part 인계

A blocks B는 B가 A의 결과를 기다린다는 뜻입니다. 실제 관계를 연결하고 단순 참고 링크와 구분합니다. Blocker가 있어도 계속할 수 있는 범위는 진행하고, 실제로 멈춘 범위·원인·재개 조건을 기록합니다.

다른 Part 작업이 필요하면:

1. Linear에서 기존 이슈를 먼저 찾습니다.
2. 기존 이슈가 없을 때만 새 이슈를 만들고 담당 Part, 재현 방법, 기대·실제 결과, 완료 조건을 적습니다.
3. 현재 이슈와 실제 Dependency 또는 Related 관계를 연결합니다.
4. 다른 Part 코드는 담당자나 이슈 근거 없이 수정하지 않습니다.

독립적인 보조 작업은 원래 이슈에 억지로 포함하지 않습니다. 이슈 담당을 바꿀 때는 책임이 실제로 바뀌는지 확인하고 이유를 남깁니다.

## 진행과 완료

- Backlog: 아직 실행 시점이 아니거나 선행 조건이 남음
- Todo: 시작할 수 있음
- In Progress: 작업 중
- In Review: 작업자 본인이 변경과 결과를 확인 중
- Done: 완료 조건과 검증을 확인함. 코드 변경은 PR의 main 반영까지 확인

작업 결과, 실제 검증 명령과 결과, 미검증 항목, 남은 문제, Branch·PR 링크를 정확히 기록합니다. 완료 전에는 계획·샘플·Mock과 실제 동작을 구분합니다. GitHub Actions는 사용하지 않으며 기존 검사 결과를 근거로 남깁니다.
