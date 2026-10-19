# Git 작업 흐름

Linear는 작업 범위와 완료 조건을, GitHub는 코드 변경과 이력을 관리합니다. GitHub Issues에 Linear 작업을 중복 등록하지 않습니다.

## 작업 시작

1. Linear 이슈의 담당 Part, 목표, Acceptance Criteria, Dependency와 허용 파일을 확인합니다.
2. git status --short --branch, 현재 Branch, Git 작성자와 remote를 확인합니다. 사용자의 변경이 있으면 목적과 Diff를 살피고 보존합니다. reset, clean, 강제 checkout으로 변경을 지우지 않습니다.
3. 모든 Part(backend·data·mobile·platform)는 매 작업 시작·재개 때 `git fetch origin`으로 원격의 최신 main을 가져옵니다. 미커밋 변경은 범위와 내용을 확인해 안전하게 보존한 뒤 Branch 전환·병합을 진행합니다. 접근 실패나 충돌이 있으면 이유를 보고하고 해결한 뒤 변경을 시작합니다.
4. 새 작업은 최신 `origin/main`에서 이슈 ID가 포함된 작업 Branch를 만듭니다. 문서 공통 작업은 setup/MIN-번호-목적, Part 작업은 <part>/MIN-번호-목적 형식을 사용합니다. 로컬 main을 통해 시작한다면 `git switch main` 후 `git pull --ff-only origin main`으로 갱신합니다. main에 직접 작업하거나 Push하지 않습니다.
5. 진행 중인 작업은 기존 Branch에서 `git merge origin/main`으로 최신 main을 반영한 뒤 재개합니다. 충돌은 양쪽 변경의 목적을 확인해 해결하며 기존 Branch·변경을 버리거나 강제 reset/rebase하지 않습니다.
6. 작업 Branch에서 `git merge-base --is-ancestor origin/main HEAD`의 종료 코드 0으로 최신 main 반영을 확인하고, `git log -1 --oneline origin/main`의 Commit을 시작 기록에 남깁니다. 갱신된 AGENTS.md·README·관련 협업 문서를 읽은 뒤 이슈 작업을 진행합니다.

Git 작성자가 실제 작업자와 다르면 확인 없이 전역 설정을 바꾸지 않습니다. 인증 토큰·비밀번호를 파일이나 명령 인자에 넣지 않습니다.

## 수정과 로컬 확인

- 해당 이슈 범위만 수정하고 기존 파일을 우선 재사용합니다.
- 이슈의 Test Method와 파트별 기존 검사만 실행합니다. 실행하지 못한 검사는 미검증으로 기록합니다.
- Commit 전 git diff --check, git diff --stat, staged diff를 확인합니다. 이슈와 관계없는 파일이나 비밀값이 들어가지 않게 합니다.
- 검토한 파일만 stage에 추가합니다. git add .로 관계없는 파일을 포함하지 않습니다. Commit 제목은 목적과 실제 Linear ID가 드러나게 씁니다. 예: docs(setup): simplify agent workflow [MIN-35].

## Push, PR, Merge

1. 자신의 작업 Branch만 GitHub에 Push합니다. 공유 Branch나 main을 강제로 Push하지 않습니다.
2. base가 main인 PR을 열고 Linear 이슈 링크, 목적, 변경 파일, 실제 검증 결과, 미확인 사항을 기록합니다.
3. 변경 작성자 각자가 자기 Diff와 실행한 검증 결과를 확인합니다. 병합 담당자는 PR 범위와 결과를 확인합니다. 팀원 수에 따른 일괄 Review·허락은 병합 조건이 아닙니다.
4. 담당자가 자기 산출물·Diff·실제 검증 결과를 확인한 뒤 Merge하고 Linear에 Branch·PR·결과를 남깁니다. 다른 팀원의 확인·승인·직접 재현·대조 회신은 병합이나 Done의 선행 조건이 아닙니다. 기존 이슈에 이 조건이 남아 있으면 개별 검증으로 정정합니다(2026-10-10 민석 결정). 실제 기능·실기기·본인 PC 검증이 필요한 항목은 증거를 확인한 뒤 완료 처리합니다.

GitHub Actions는 저장소에서 사용하지 않습니다. .github/workflows와 필수 CI 상태를 새로 만들지 않습니다. 기존 검사 결과와 수동 QA를 구분해 기록합니다.

금요일 주간 마감에는 해당 주 산출물의 개별 검증·필요한 PR 병합·Linear 결과·인계를 끝냅니다. 이후 새로 배정된 본인 task도 이슈 범위와 Dependency에 따라 당일 실행합니다. 마감 때문에 검증을 생략하거나 미실행 결과를 완료로 기록하지 않습니다. [금요일 절차](LINEAR_WORKFLOW.md#금요일-주간-마감과-새-배정)를 따릅니다.

## Shared 파일과 충돌

README, 루트 안내 문서, docs/, .gitignore, .env.example은 여러 Part에 영향을 줄 수 있습니다. 계약·공통 파일 변경은 관련 이슈와 담당자를 확인합니다. 충돌이 나면 양쪽 변경의 목적과 최신 main을 비교해 해결하고, 검증이 필요하면 다시 실행합니다. 근거 없이 한쪽 변경을 통째로 덮어쓰지 않습니다.
