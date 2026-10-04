# 진주동행버스

진주시 버스 이용 경험을 개선하기 위한 팀 프로젝트입니다.

[GitHub 저장소](https://github.com/minsdevs/jinju-companion-bus)는 비공개로 시작합니다. 팀원은 각자의 GitHub 계정으로 초대받아 접근합니다.

## 현재 상태

**Initial Setup** — 협업 문서와 상위 디렉터리만 준비했습니다. 실행 가능한 앱, 서버, 데이터 파이프라인은 아직 없습니다. 채택한 개발 기준은 Backend Spring 계열, Mobile RN/Expo입니다. 실제 버전·구조·데이터 계약은 해당 Linear Task에서 검증합니다.

본격 개발 기간은 **2026년 10월 6일~31일**입니다. 팀원은 최신 Linear 기획서와 자기 이슈의 날짜별 체크리스트를 기준으로 작업합니다. Fibery의 결정·일정은 민석이 관리하고 Linear에 반영합니다.

| 담당 | 집중 기간 | 할 일 |
| --- | --- | --- |
| Backend · 민석 | 10/06~30 | 서버·DB·실제 데이터 연결·평가·서버 하차 알림 개발과 오류 수정 |
| Mobile · 희원 | 10/06~30 | 앱 화면·설치 준비·일반 알림·서버 연결 개발과 오류 수정 |
| Data · 현준 | 10/06~16 | 실제 데이터 검증·규칙·샘플·재현 방법·한계 인계. 이후 데이터 문제 요청 때만 지원 |
| Platform · 석환 | 10/26~31 | 전체 테스트·설치·수정 재검사·수동 배포·최종본·전달 점검 |

**10/23 새 기능 중단 → 10/26 전체 QA 시작 → 10/28 출시 후보 확인 → 10/30 최종본 고정 → 10/31 네 명 모두 전달·백업 점검**입니다. 설치·서명·알림 준비는 희원이 10/08까지 확인하며 석환의 초반 정기 배정은 없습니다. QA는 실제 사용 순서와 오류 상황을 검사하는 일입니다. 기본 배정은 민석73시간·희원73시간·현준33시간·석환21시간이며 완료 보장이 아닌 계획 가정입니다. 현준은 인계 후 전체 최대4시간의 조건부 지원 여유를 두고, 희원의 선택 기능 최대4시간은 기존 배정 안에서 사용합니다.

이 저장소는 **GitHub Actions를 사용하지 않습니다.** 계정의 실행 분 한도가 소진되어 저장소 Actions도 비활성화했습니다. 각 파트의 기존 lint/typecheck/test/build 검사를 로컬에서 직접 실행하고 명령·코드 버전·실제 결과를 Linear/PR에 기록합니다. Platform은 이 근거와 실기기 QA를 확인한 뒤 staging과 최종본을 수동 배포합니다. 자동 검사를 없앤 것이 테스트를 생략한다는 뜻은 아닙니다.

제품이 지향하는 목적은 다음과 같습니다. 아래 항목은 구현 완료 목록이 아닙니다.

- 도착 예정 차량 정보 제공
- 최근 운행 및 승객 경험에 기반한 정보 제공
- 탑승 중 다음 정류장 관련 정보 제공

## 팀과 도구

| 표시 이름 | Part ID | 주요 AI |
| --- | --- | --- |
| Backend · 민석 | backend | Claude |
| Data · 현준 | data | 공용 ChatGPT / Codex |
| Mobile · 희원 | mobile | 공용 ChatGPT / Codex |
| Platform · 석환 | platform | 공용 ChatGPT / Codex |

- **Linear**: 모든 개발·조사·검증·문서·버그·의사결정·Blocker·Dependency의 Source of Truth
- **Fibery**: 민석이 혼자 관리하는 제품 기획·결정 원문·일별 계획. 팀원 가입·초대·설치·AI 연결은 필요 없습니다. 민석은 변경 사항을 Linear에 공유합니다.
- **GitHub**: 코드, 변경 이력, Branch, PR, Review 관리. GitHub Issues를 별도 Task 관리 시스템으로 운영하지 않습니다.
- **AI Coding Agent**: Task 범위 안의 코드·분석·작업 보조. 공용 AI 로그인이나 Linear 연결 계정으로 실제 작업자를 추정하지 않습니다.

[Linear 프로젝트](https://linear.app/minsdevs/project/진주동행버스전공종합설계pbl-af5971f02755)에서 현재 Task와 담당자를 확인합니다. 실제 Issue ID는 `MIN-*`입니다. GitHub 계정은 네 명이 각자 사용합니다.

공용 AI는 매 새 작업 시작 시 실제 이용자의 **이름과 Part**를 확인합니다. 요청에 정보가 없으면 먼저 묻고 해당 Task와 대조합니다.

## 10/04~05 · 처음 쓰는 팀원 준비

팀원은 **GitHub·Linear·Codex**만 준비한다. **Fibery는 민석만 관리**하며 팀원 가입·초대·설치·AI 연결이 필요 없다. 민석은 결정과 일정이 바뀌면 이 문서와 해당 Linear 이슈에 같은 내용을 먼저 반영한다. 팀원과 AI는 Linear·저장소에 공유된 최신 내용을 읽고, 의문과 검증 결과를 Linear에 남긴다.

### 민석이 먼저 할 일

1. 현준·희원·석환에게 **GitHub ID / Linear 초대받을 이메일 / PC 운영체제**를 받는다. 비밀번호나 인증 코드는 받지 않는다.
2. GitHub 저장소 **Settings → Collaborators → Add people**에서 본인 계정을 초대하고, Linear **Settings → Administration → Members → Invite**에서 초대한다. 각자 초대를 수락하고 저장소·프로젝트가 열리는지 확인한다.
3. [초기 문서 PR #1](https://github.com/minsdevs/jinju-companion-bus/pull/1)은 main에 반영됐다. 팀원은 초대 수락 후 최신 main을 받는다. 이후에도 본인 Diff·실제 검증 확인 후 병합하며 다른 팀원 1명의 승인은 필수가 아니다.
4. 기존 이슈의 실제 담당 계정에 현준/data·희원/mobile·석환/platform을 연결한다. 역할 안내를 새로 복제하지 않는다.
5. 세 명이 아래 읽기 시험을 끝냈는지 MIN-35에 체크한다. 접근 확인 전에는 준비 완료로 표시하지 않는다.

### 팀원이 따라 할 순서

1. 자기 GitHub 계정으로 저장소 초대를 수락한다. Linear 초대도 수락하고 **브라우저에서** 프로젝트를 연다. Linear 앱 설치는 선택이다.
2. [OpenAI 공식 앱 안내](https://learn.chatgpt.com/docs/app)에서 PC 운영체제에 맞는 앱을 설치하고 안내받은 ChatGPT 계정으로 로그인한다. 앱에서 **Codex**를 선택한다. 현재 공식 안내는 ChatGPT 데스크톱 앱 안의 Codex로 연결된다.
3. Git이 익숙하지 않으면 [GitHub Desktop](https://desktop.github.com/download/)을 설치하고 **자기 GitHub 계정**으로 로그인한다. **File → Clone Repository → URL**에 `https://github.com/minsdevs/jinju-companion-bus.git`를 넣어 PC로 받는다. 이미 받았다면 새 복제 대신 최신 main을 받는다.
4. Codex에서 프로젝트를 추가하고 방금 받은 **jinju-companion-bus 폴더**를 연다. 다운로드한 사진이나 빈 폴더에서 개발하지 않는다.
5. **공용 Codex의 기존 Linear 연결을 유지**하고 새 대화를 연다. Linear는 **민석 명의로 이미 연결**돼 있다. 팀원별 개인 계정 재연결·기존 연결 해제·새 계정 추가는 준비 절차에 포함하지 않는다. GitHub·Git·gh는 각자 본인 계정과 Commit 작성자를 사용한다. 본인의 Linear 계정은 브라우저 접근과 실제 담당자 배정에 사용한다.
6. 아래 읽기 시험으로 이슈와 저장소가 모두 보이는지 확인한다. PC에서 플러그인이 안 보이거나 인증 요청·오류가 나오면 막힌 단계·오류·PC 종류를 민석에게 알리고 기존 연결을 임의로 바꾸지 않는다. 다른 PC의 설치·접근 성공은 각 PC의 시험으로 확인한다. AI의 Linear 변경 작성자에는 연결 계정인 민석이 표시될 수 있으므로 결과에 **실제 작업자·파트·MIN 번호**를 남기고 실제 담당자는 해당 팀원으로 유지한다.

### 개발 전 읽기 시험 — 코드는 아직 바꾸지 않는다

현준은 **MIN-37**, 희원은 **MIN-38**, 석환은 **MIN-34**를 사용한다. 석환의 이 시험은 접근 준비이며 10/26 이전 정기 개발 배정이 아니다.

```text
진주동행버스 프로젝트다.
실제 작업자: [현준/희원/석환]
파트: [data/mobile/platform]
확인할 Linear 작업: [MIN-37/MIN-38/MIN-34]
지금은 개발 전 접근 확인이다. 코드를 바꾸거나 작업을 완료 처리하지 마라.
내 로컬 저장소의 AGENTS.md·README와 Linear 00/01 문서·지정 이슈를 읽어라.
읽은 저장소 경로, 작업 제목, 담당 파트, 일정, 시작 전에 필요한 결과, 사람이 확인할 완료 조건을 쉽게 설명하라.
Linear는 기존 민석 명의 연결을 유지하고 GitHub·gh는 본인 계정인지 확인하라.
Linear가 안 보이면 보았다고 말하지 말고 실제 오류와 플러그인 표시 여부를 보고하라. 기존 연결의 해제·개인 계정 재연결·새 계정 추가를 진행하지 마라.
연결 계정 이름만 보고 실제 작업자를 추정하거나 담당자를 민석으로 바꾸지 마라.
Fibery는 민석만 관리하므로 접근하거나 가입을 요구하지 마라.
```

**준비 완료:** GitHub 초대 수락 + Linear 프로젝트/자기 이슈 열림 + PC 저장소 폴더 열림 + AI가 지정 이슈와 AGENTS.md를 실제로 읽음. 브랜치·Commit 작성자는 본인인지 작업 전에 확인한다.

**10/06 첫 작업:** 민석/backend **MIN-36** 서버 실행, 현준/data **MIN-37** 실제 API 확인, 희원/mobile **MIN-38** 화면 이동 정리. 석환/platform은 **10/26 MIN-68** 전체 QA부터 정기 작업을 시작한다. 첫날부터 전체 앱이 실행되는 상태는 아니다.

공식 설치·연결 참고: [OpenAI 앱](https://learn.chatgpt.com/docs/app), [OpenAI Plugins](https://learn.chatgpt.com/docs/plugins), [Linear 초대](https://linear.app/docs/invite-members), [GitHub Desktop 복제](https://docs.github.com/en/desktop/adding-and-cloning-repositories/cloning-and-forking-repositories-from-github-desktop).

## 구조

```text
jinju-companion-bus/
├── backend/        # 민석: Backend
├── data/           # 현준: Data
├── mobile/         # 희원: 앱 화면·설정·일반 알림; 석환: 마지막 주 설치·QA
├── docs/           # 공통 협업 문서
├── AGENTS.md       # 기존 공통 규칙을 읽는 AI 진입점
├── CLAUDE.md       # 동일 규칙 참조
├── .env.example    # 현재는 설명 주석만; 실제 변수는 개발 Task에서 정의
├── .gitignore
└── README.md
```

`backend/`, `data/`, `mobile/`에는 빈 디렉터리를 Git에서 유지하는 `.gitkeep`만 있습니다. 현재 단계에서 별도 `platform/`, Framework 프로젝트, CI/CD, 실행 명령을 만들지 않습니다.

## 개발 시작 전 읽을 문서

AI는 [AGENTS.md](AGENTS.md)에서 시작하고 Claude는 [CLAUDE.md](CLAUDE.md)를 통해 같은 문서를 읽습니다. 팀원은 최신 [00 · 팀원 시작 안내](https://linear.app/minsdevs/document/00-팀원-시작-안내-설치첫-작업10월-일정-bdd8f6e6fc65)와 [01 · 작업 규칙·AI 사용·개발 상세 기준](https://linear.app/minsdevs/document/01-작업-규칙ai-사용개발-상세-기준-8cf3f6a18d68)을 확인합니다. Fibery 원문 확인과 동기화는 민석이 맡습니다.

1. [프로젝트 구조와 담당 영역](docs/PROJECT_STRUCTURE.md)
2. [Git 작업 순서와 PR 규칙](docs/GIT_WORKFLOW.md)
3. [Linear Task·Dependency·Cross-Part 운영](docs/LINEAR_WORKFLOW.md)
4. [공용 AI 계정의 작업자 식별과 작업 범위](docs/AI_WORKFLOW.md)

기본 흐름은 `Linear Task 확인 → 작업자 / Part 확인 → Dependency 확인 → Git 상태 확인 → main 최신화 → Task Branch → 작업 / 검증 → Diff / Commit / Push → PR / 본인 확인 / Merge → Linear Done`입니다. 다른 팀원 1명의 PR 검토는 필수가 아닙니다.

작업 중 범위 밖 문제가 발견되면 별도 Linear Issue로 기록합니다. 다른 Part 문제는 담당자에게 Issue와 Dependency로 전달합니다.
