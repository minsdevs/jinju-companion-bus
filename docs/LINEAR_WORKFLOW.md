# Linear 작업 흐름

**Linear는 모든 작업의 Source of Truth입니다.** 무엇을 / 왜 / 누가 / 어떤 조건으로 하는지 기록합니다. GitHub는 실제 코드 변경을 기록합니다.

개발, 분석, 조사, API·데이터 검증, 버그, 문서, 리팩터링, 테스트, 기술 의사결정, 다른 Part 요청, Blocker, Dependency, 발견한 문제, 후속 작업, Release 작업을 모두 Linear Task에서 관리합니다. 본격 개발 이후에는 Task 없이 이러한 작업을 시작하지 않습니다. 이번 Initial Setup은 현재 사용자 요청으로 수행하며 기능 개발은 시작하지 않습니다.

[현재 프로젝트](https://linear.app/minsdevs/project/진주동행버스전공종합설계pbl-af5971f02755)의 기존 안내 4개·실행 38개를 사용합니다. 기간은 2026-10-06~31이며 최신 기획서와 실제 관계를 확인합니다. AI가 기존 이슈를 복제하거나 미래 전체 일정·Dependency를 근거 없이 새로 확정하지 않습니다.

## 실제 Workspace에 맞추기

2026-10-04 조회 기준 팀은 `Mins`, Issue ID는 `MIN-*`입니다. 작업할 때 다시 현재 설정을 확인합니다.

| Part | 담당자 | 기존 담당 라벨 |
| --- | --- | --- |
| Backend | 민석 | `Backend · 민석` |
| Data | 현준 | `Data · 현준` |
| Mobile | 희원 | `Mobile · 희원` |
| Platform | 석환 | `Platform · 석환` |
| Shared | 둘 이상의 Part | Description에 `Part: Shared`와 참여 Part, 조율 담당자를 명시 |

기존 `Role` 라벨 그룹과 `조사`, `의사결정`, `Bug`, `Feature`, `Improvement` 라벨도 있습니다. 작업 성격에 맞는 기존 항목을 우선하고 같은 역할의 Field / Label / Workflow를 중복 생성하지 않습니다. 새 Shared 라벨은 이번에 만들지 않습니다.

Assignee는 실제 작업자에 해당하는 Workspace 사용자가 확인될 때 설정합니다. 아직 가입하지 않았거나 사용자 매핑이 확인되지 않은 팀원은 임의로 민석에게 배정하지 않습니다. 기존 담당 라벨과 본문 `담당자: 이름`으로 책임을 명확히 남기고 계정 등록 후 올바른 사람으로 배정합니다. 로그인 계정, Issue 생성자, Linear 연결 계정만 보고 현재 작업자를 추정하지 않습니다.

공용 AI는 매 새 작업 시작 시 요청자의 이름과 Part를 확인합니다. 입력에 없으면 먼저 묻고, 현재 Task의 담당 정보와 대조합니다. 이미 확인한 동일 작업 중에는 중복 질문하지 않습니다.

이름·Part만 입력되면 민석/backend MIN-31, 현준/data MIN-32, 희원/mobile MIN-33, 석환/platform MIN-34의 안내에서 현재 한국 날짜·진행 상태·우선순위·선행 결과로 진행할 기존 실행 이슈 한 개를 찾습니다. MIN 번호를 먼저 입력하도록 요구하지 않습니다. 선택한 이슈와 범위를 짧게 설명하고, 기존 연결로 해당 프로젝트·이슈의 진행 상태·결과·관련 문제 기록을 AI가 수정합니다. 일반적인 기록마다 민석의 별도 승인을 요구하지 않으며 실제 담당자·파트를 유지합니다. 완료 조건·검증·main 반영 확인 전에는 코드 작업을 Done으로 처리하지 않습니다.

## Task의 기본 정보

기존 Field와 라벨에 들어가는 정보는 그 항목을 사용하고, 별도 Field가 없는 정보는 Description에 적습니다. 새 Custom Field가 필수라는 의미가 아닙니다.

```text
Title:
Part / 담당자 / Assignee:
Priority / Status:
Description:
Why:
Acceptance Criteria:
Dependency:
Blocked By:
Blocks:
Expected Files:
Shared Files:
Test Method:
Decision / Notes:
GitHub Branch:
GitHub PR:
```

Priority는 영향과 긴급도를 기준으로 기존 체계를 사용합니다. Expected Files는 예상 범위이며, 실제 범위가 확대되면 Task에서 이유를 확인합니다.

## 상태와 Dependency

기존 상태 `Backlog → Todo → In Progress → In Review → Done`을 사용합니다. `Canceled`, `Duplicate`도 존재하며 필요한 경우 근거를 남깁니다.

| 상태 | 의미 |
| --- | --- |
| Backlog | 필요하지만 아직 실행 시점이 아님 |
| Todo | Dependency를 확인했고 착수 가능한 상태 |
| In Progress | 실제 작업 중 |
| In Review | 작업자 본인이 PR·결과를 확인하는 단계. 다른 팀원 승인 대기는 필수가 아님 |
| Done | Acceptance Criteria와 검증 완료. 코드 변경은 main Merge 이후 |

현재 Workspace에는 **Blocked 상태가 없습니다.** 새 상태를 만들지 않고 기존 상태를 유지하면서 본문에 `진행 여부: Blocked`, `Blocked Reason`, 필요한 상대 Task와 재개 조건을 적고 실제 `blocked by / blocks` 관계를 설정합니다. 상태만 보고 착수 가능하다고 판단하지 않습니다. 추후 기존 Workflow에 Blocked가 생기면 팀 운영 기준에 맞춰 사용합니다.

`A blocks B`는 B가 A의 결과를 기다린다는 뜻이며, B의 `Blocked By`는 A입니다. 참고 관계인 Related와 작업을 막는 Dependency를 구분합니다. 단순히 ID를 본문에 적는 것만으로 실제 관계가 설정됐다고 보고하지 않습니다.

상대 Part 작업이 필요해도 현재 작업을 계속할 수 있으면 `In Progress`를 유지하며 Dependency를 기록합니다. 더 진행할 수 없을 때만 Blocked 사유와 재개 조건을 명시합니다. 현재 Task의 Dependency를 읽고 미해결 조건을 확인한 후 시작합니다.

## 기본 작업 순서

1. Task 제목과 Description / Acceptance Criteria / Dependency / Notes를 모두 확인합니다.
2. 현재 작업자, Assignee 또는 담당자 라벨, Part, Priority, Blocker, 수정 범위를 확인합니다.
3. Git 상태와 Author를 확인하고 깨끗한 작업 공간에서 main을 최신화합니다.
4. Task ID를 포함한 Branch에서 작업하고 검증합니다.
5. Diff 검토, Commit, 본인 Branch Push, PR, 본인의 결과 확인, Merge를 수행합니다. 다른 팀원 1명의 PR 검토는 필수가 아닙니다.
6. 구현 결과·검증·남은 문제·추가 Issue·Branch·PR을 Task에 남깁니다.
7. 코드 작업은 main Merge 이후 완료 조건을 확인하고 Done으로 전환합니다. 조사·문서 등 코드 변경이 없는 Task는 명시된 완료 조건과 검증 결과로 판단합니다.

## 새 문제와 기술 결정

현재 Task에 명확히 포함된 문제는 그 범위에서 처리합니다. 독립 문제는 기존 Issue를 검색한 뒤 없으면 새 Task를 만들고 담당 Part / 실제 담당자 / 영향 / 관련 Task를 기록합니다. 원래 Task를 막는 문제는 Dependency도 연결합니다. 범위 밖 문제를 몰래 같이 고치거나 기록 없이 넘기지 않습니다.

API 구조, DB 구조, Public API 교체, 차량 식별, Framework 전환, Shared Types, 인증, Background 방식 같은 중요한 결정은 현재 Task의 Decision / Notes 또는 별도 의사결정 Task에 선택지·근거·담당자·미결 조건을 남깁니다. 미결 결정을 구현 완료로 처리하지 않습니다.

## Cross-Part 전달

다른 Part 문제를 발견했을 때 그 Part 코드를 임의로 수정하지 않습니다.

1. 원인과 영향을 확인하고 담당 Part를 판단합니다.
2. 기존 Issue를 검색합니다. 있으면 연결하고, 없으면 해당 Part의 새 Issue를 만듭니다.
3. 실제 담당자에게 배정하거나 기존 담당 라벨과 본문 이름을 기록합니다.
4. 원래 Task와 Dependency / Related 관계를 필요에 맞게 연결합니다.
5. 원래 Task가 더 진행할 수 없으면 Blocked 사유와 재개 조건을 기록합니다.

전달할 Issue에는 최소한 다음을 남깁니다.

```text
발견한 사람:
발견된 Task:
요청 대상 Part:
담당자 / Assignee:
문제:
발생 상황 / 재현 방법:
기대 결과:
실제 결과:
현재 Task에 미치는 영향:
상대 Part가 해결해야 할 것:
관련 파일 / API:
Acceptance Criteria:
Priority:
관련 Task / Blocked By / Blocks:
```

예: Mobile Task에서 필요한 API 응답 필드가 없으면 Backend Issue를 검색하거나 생성하여 민석에게 전달하고, `Backend Issue blocks Mobile Task`를 연결합니다. ID는 Linear가 발급한 실제 값을 사용합니다. 이 예시는 API 필드나 미래 작업을 지금 확정한다는 뜻이 아닙니다.

| 발견한 Part | 필요한 작업 예시 | 전달 대상 |
| --- | --- | --- |
| Data | API 변경, 서버 검증, 저장 필요 | Backend / 민석 |
| Backend | BIS/TAGO 응답, 차량 식별, 갱신주기 검증 | Data / 현준 |
| Mobile | Endpoint / 응답 / 오류 계약 보완 | Backend / 민석 |
| Backend | 앱 Parameter / UI / API 연결 변경 | Mobile / 희원 |
| Mobile | 서버 알림 발송 / 탑승 이벤트 / 실제 원천 연결 | Backend / 민석 |
| Platform | 앱 권한 / 알림 클릭 / 기기 설정 / 화면 오류 | Mobile / 희원 |
| Backend / Mobile / Platform | 인계 후 데이터 규칙·원본 의문 | Data / 현준 — MIN-66으로 요청 때만 지원 |
| Backend / Mobile | 마지막 주 설치 / QA / 수동 배포 문제 | Platform / 석환 |

원래 Task는 맞고 보조 작업이 필요한 경우 **원래 Task를 유지하고 새 보조 Issue를 만듭니다.** Task 자체가 잘못 배정됐을 때만 기존 Part / Assignee를 바꾸고 변경 이유를 기록합니다.

상대 Issue가 해결되면 결과와 PR을 확인하고 원래 Task의 검증을 수행합니다. 실제로 해소된 Blocker와 미해결 조건을 구분하여 관계·사유를 갱신하고 재개 가능함을 기록합니다. Todo 또는 In Progress로 돌아가 최신 main을 반영한 뒤 재개합니다. 해결 이력과 관련 Issue 링크는 남깁니다.

## 완료와 기록 보존

10/26부터 Platform MIN-68/72가 전체 QA·설치·수동 배포·최종본을 주도합니다. Backend/Mobile은 받은 버그를 재현→자기 영역 최소 수정→기존 기능 재검사→PR/버전·문서 인계하고 Platform이 같은 시나리오로 재검사합니다. 현준의 자료는 10/16 인계본을 재사용하며 데이터 원인 문제만 MIN-66으로 요청합니다. QA와 서버/앱 수정은 병렬 시작하고 출시 후보 승인만 실제 결과를 기다립니다. 선택 기능 MIN-64는 QA를 막는 선행이 아닙니다. 순환 대기를 만들지 않으며 10/23 새 기능 중단·10/30 최종본 고정·10/31 전달/백업/복구 점검을 유지합니다.

GitHub Actions 없이 각 파트 기존 검사 명령을 로컬에서 직접 실행합니다. 명령·코드 버전·실제 성공/실패 결과를 이슈와 PR에 남기고 Platform이 이를 확인한 뒤 수동 staging 배포·빌드·최종본 고정·복구를 진행합니다. Actions 성공 배지를 완료 증거로 요구하거나 workflow 생성 작업을 추가하지 않습니다.

```text
구현 / 작업 결과:
테스트 방법 / 결과 / 미검증 항목:
남은 문제:
발견된 추가 Issue:
GitHub Branch / PR:
Cross-Part Issues:
Blocked By:
Blocks:
Handoff Reason:
```

Cross-Part Issue가 없으면 `없음`으로 명시합니다. 테스트 성공, PR 생성, Merge, 실기기 검증을 구분하고 실제 확인한 결과만 기록합니다.

잘못 생성한 Task는 정확한 대상을 확인한 뒤 삭제할 수 있습니다. 완료 Task는 이력으로 남기며 완료됐다는 이유로 삭제하지 않습니다. Project / Cycle / 다수 Task 대량 삭제는 대상과 영향, 요청 권한을 별도로 확인합니다.
