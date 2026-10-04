# Git 작업 흐름

GitHub는 코드와 변경 이력을 관리합니다. 작업의 목적·담당자·완료 조건은 Linear에서 관리합니다. GitHub Issues에 같은 Task를 중복 작성하지 않습니다.

## 계정과 용어

GitHub는 팀원 각자의 계정을 사용합니다. AI 계정 공유와 GitHub 계정 공유는 다릅니다.

- `main`: 검토를 거쳐 합친 기준 코드
- Branch: 하나의 Task를 작업하는 독립적인 변경 공간
- Commit: 검토한 파일 변경을 로컬 이력에 저장
- Push: 내 Branch의 Commit을 GitHub에 업로드
- PR(Pull Request): 내 Branch를 main에 합치기 위한 변경·검증·Review 요청
- Merge: 검토된 PR을 main에 합치는 작업

## 1. Task와 저장소 확인

현재 작업자, Part, 실제 Linear Issue ID를 확인하고 제목뿐 아니라 Description / Why / Acceptance Criteria / Dependency / Notes까지 읽습니다. Blocker가 있다면 시작 가능한 범위를 먼저 판단합니다.

처음에는 비공개 [GitHub 저장소](https://github.com/minsdevs/jinju-companion-bus)의 접근 초대를 본인 계정으로 수락합니다. GitHub **Code → Clone URL**을 사용할 수 있습니다. 아래는 이 저장소의 HTTPS Clone 방법입니다. 이후 예시의 `<...>`는 실제 값으로 바꾸는 자리 표시자입니다.

```sh
git clone https://github.com/minsdevs/jinju-companion-bus.git
cd jinju-companion-bus
git status --short --branch
git branch --show-current
git remote -v
git config user.name
git config user.email
```

Git Author가 현재 작업자와 다르면 보고하고 본인 정보를 확인한 후 설정합니다. AI가 연결 계정만 보고 전역 Git 설정을 변경하지 않습니다. 인증 Token이나 비밀번호는 채팅·파일·명령 인자에 넣지 않습니다.

## 2. main 최신화와 Task Branch

먼저 `git status`를 확인합니다. 변경 파일이 있으면 목적과 담당자를 확인하고 보존합니다. AI가 `reset --hard`, `clean`, 강제 checkout 등으로 기존 작업을 지우지 않습니다.

작업 공간이 깨끗하고 원격 main이 존재할 때:

```sh
git switch main
git pull --ff-only origin main
git switch -c setup/MIN-35-bootstrap-docs
```

위 Branch는 이름 형식의 예시입니다. 실제 작업의 Issue ID와 짧은 목적을 사용하고 이미 있는 Branch를 재사용할지 먼저 확인합니다. `--ff-only`가 실패하면 로컬/원격 변경을 분석하며 강제로 덮어쓰지 않습니다.

| Part / 작업 | Branch 이름 예시 |
| --- | --- |
| Backend | `backend/MIN-36-server-setup` |
| Data | `data/MIN-37-api-check` |
| Mobile | `mobile/MIN-38-screen-flow` |
| Platform | `platform/MIN-68-integration-qa` |
| 초기 세팅 | `setup/MIN-35-bootstrap-docs` |
| 문서 / 버그 | `<part>/MIN-<번호>-<영문-목적>` — 실제 담당 Part와 작업 목적 사용 |

현재 Workspace의 Issue ID는 `MIN-*`입니다. [명명 기준](https://linear.app/minsdevs/document/01-명명-규칙ai-세션github파트-인계-8cf3f6a18d68)에 따라 Branch는 소문자 Part ID와 실제 Issue ID를 사용합니다.

기본은 **Linear Task 1개 = Branch 1개 = PR 1개**입니다. 필요한 예외는 Linear에 이유와 연결 관계를 남깁니다. main에서 직접 기능 개발하거나 main으로 직접 Push하지 않습니다. 빈 저장소의 최초 main 기준 Commit은 팀이 소유자·가시성·작성자·최초 등록 방법을 확인한 뒤 한 번만 만드는 초기화 예외입니다. 이후 변경은 Task Branch와 PR을 사용합니다.

## 3. 작업과 검증

- 현재 Task 범위만 수정합니다. 새 독립 문제는 Linear에서 검색 후 별도 Issue로 기록합니다.
- 현재 존재하는 테스트와 Task의 Test Method를 실행합니다. 실행하지 않은 검증은 `미검증`으로 기록합니다.
- Shared File은 변경 전에 Task에 적고 겹치는 작업의 순서와 Dependency를 조율합니다.
- Commit 전에 Secret, 불필요한 생성물, 타인의 변경이 섞이지 않았는지 확인합니다. `.gitignore`는 이미 추적된 Secret을 자동 제거하지 않습니다.

```sh
git status --short
git diff --stat
git diff --check
git diff
git add <이번-Task의-검토한-파일들>
git diff --cached --stat
git diff --cached
git commit -m "docs(setup): align collaboration workflow [MIN-35]"
git push -u origin <내-Task-Branch>
```

Diff에는 파일 내용이 보입니다. Secret 의심 파일은 내용을 출력하지 말고 경로와 추적 여부만 확인합니다. 검토하지 않은 파일까지 `git add .`로 묶지 않습니다. 본인 Branch에만 Push하며 공유 Branch나 main을 강제로 Push하지 않습니다.

Commit은 `feat`, `fix`, `docs`, `refactor`, `test`, `chore` 중 목적에 맞는 간단한 Conventional Commit 형식과 실제 Task ID를 사용합니다. 예: `fix(data): handle empty response [MIN-37]`. `update`, `final2`, `여러가지 수정`처럼 목적을 알 수 없는 메시지는 피합니다.

## 4. PR, Review, Merge

GitHub에서 **Pull requests → New pull request**를 열고 base는 `main`, compare는 내 Task Branch로 선택합니다. PR 제목은 `[MIN-번호][part] 짧은 목적`으로 쓰고 본문에 실제 Linear 링크를 포함합니다. 작업자가 Diff와 실제 검증 결과를 직접 확인한 뒤 Merge합니다. 다른 팀원 한 명의 PR 검토나 승인은 필수가 아니며 필요할 때만 요청합니다. 아래 내용을 본문에 직접 적으면 됩니다. 현재는 별도 자동 PR Template을 만들지 않습니다.

```text
Linear Task: 실제 ID와 URL
목적:
변경 사항:
주요 수정 파일:
Shared File 수정 여부:
Dependency / Blocked By / Blocks:
테스트 방법과 실제 결과:
알려진 문제 / 미검증 항목:
Review 시 확인할 부분:
```

Linear에 Branch / PR URL / 검증 결과를 남기고 본인이 결과를 확인하는 동안 `In Review`로 전환합니다. 다른 팀원의 승인을 기다릴 필요는 없습니다. 추가 의견을 요청했다면 필요한 수정과 재검증을 반영한 뒤 Merge합니다. 코드 작업은 **main Merge와 완료 조건 검증 이후** `Done`으로 바꿉니다. PR 생성이나 코드 작성만으로 Done 처리하지 않습니다.

GitHub–Linear 자동 연동은 아직 검증하지 않았습니다. 연동 확인 전에는 Branch와 PR 링크를 Linear에 수동으로 기록합니다. 이번 초기 문서 작업에는 Branch Protection을 설정하지 않습니다. 실제 보호 기능·로컬 검사 결과·수동 staging 배포 검증은 마지막 주 MIN-68에서 다루며 다른 팀원 1명의 PR 승인을 필수 조건으로 설정하지 않습니다. 다른 Part의 파일·공통 계약 변경은 기존 담당자와 범위와 인계를 조율합니다.

GitHub Actions는 저장소에서 비활성화했으며 `.github/workflows/**`를 만들거나 활성화하지 않습니다. Actions 필수 상태 검사도 요구하지 않습니다. 작업자는 기존 각 파트 검사 명령을 로컬에서 직접 실행하고 명령·코드 버전·실제 성공/실패 결과를 PR과 Linear에 남깁니다. 테스트 실패를 숨기거나 검사를 삭제해 통과로 기록하지 않습니다. Platform이 이 근거와 실기기 QA를 확인한 뒤 수동 배포·버전 고정·복구를 진행합니다.

팀원 초대는 저장소 소유자가 **Settings → Collaborators → Add people**에서 각 팀원의 실제 GitHub ID를 확인해 진행합니다. 초대 발송, 수락, Clone 성공은 각각 확인합니다. 아직 확인하지 않은 계정의 접근 권한을 완료로 기록하지 않습니다.

## Shared File과 Conflict

현재 공유 파일은 README, `.gitignore`, `.env.example`, `AGENTS.md`, `CLAUDE.md`, `docs/`입니다. 추후 존재하게 될 `package.json`, lock file, `app.json`, `app.config.*`, `tsconfig.json`, API client, shared types, navigation root, native config도 공유 후보입니다. 이 목록 때문에 파일을 미리 만들지 않습니다.

같은 파일이나 계약을 바꾸는 Task는 Linear의 Shared Files에 명시하고 필요하면 순서 / Dependency를 연결합니다. 독립적인 파일은 병렬로 작업할 수 있습니다.

네 명이 각자의 컴퓨터에서는 각자 Clone을 사용합니다. 같은 컴퓨터의 여러 AI 세션이 병렬로 코드 변경을 할 때만 별도 worktree로 작업 공간을 분리하며 기본 경로는 `../worktrees/<part>-MIN-<번호>`입니다. 한 폴더에서 여러 세션이 Branch를 바꾸거나 같은 파일을 동시에 수정하지 않습니다. 현재 초기 세팅에는 worktree를 추가하지 않습니다.

Conflict가 생기면 파일, 양쪽 Branch의 목적, 관련 Task, main의 변경 의도를 확인합니다. 근거 없이 `ours` / `theirs` 전체를 선택하지 않습니다. 양쪽 의도를 보존할 해결안을 검토하고 해결 후 Diff와 필요한 검증을 다시 확인합니다. 판단이 어려운 계약 변경은 해당 Part에 Linear로 전달합니다.
