# 진주동행버스

진주시 버스 이용 경험을 개선하기 위한 팀 프로젝트입니다.

[GitHub 저장소](https://github.com/minsdevs/jinju-companion-bus)는 비공개로 시작합니다. 팀원은 각자의 GitHub 계정으로 초대받아 접근합니다.

## 현재 상태

**Initial Setup** — 협업 문서와 상위 디렉터리만 준비했습니다. 실행 가능한 앱, 서버, 데이터 파이프라인은 아직 없습니다. 채택한 개발 기준은 Backend Spring 계열, Mobile RN/Expo입니다. 실제 버전·구조·데이터 계약은 해당 Linear Task에서 검증합니다.

본격 개발 기간은 **2026년 10월 6일~31일**입니다. 최신 Linear 기획서와 Fibery 일별 일정을 기준으로 작업합니다. 초반에는 Data 검증·Backend 초기·Mobile Mock을 병렬로 진행하고 Platform은 최소 실행을 지원합니다. 셋째 주 실차 통합·Freeze 후 마지막 주에는 Platform QA→각 파트 버그 수정·회귀→Platform 재검증→RC·Release를 진행합니다. 계획 배정은 Backend/Data/Mobile 각 73시간, Platform 57시간입니다.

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
- **Fibery**: 제품 기획·결정 원문·일별 계획. 실행 상태와 기술 검증 결과는 연결된 Linear에서 확인합니다.
- **GitHub**: 코드, 변경 이력, Branch, PR, Review 관리. GitHub Issues를 별도 Task 관리 시스템으로 운영하지 않습니다.
- **AI Coding Agent**: Task 범위 안의 코드·분석·작업 보조. 공용 AI 로그인이나 Linear 연결 계정으로 실제 작업자를 추정하지 않습니다.

[Linear 프로젝트](https://linear.app/minsdevs/project/진주동행버스전공종합설계pbl-af5971f02755)에서 현재 Task와 담당자를 확인합니다. 실제 Issue ID는 `MIN-*`입니다. GitHub 계정은 네 명이 각자 사용합니다.

공용 AI는 매 새 작업 시작 시 실제 이용자의 **이름과 Part**를 확인합니다. 요청에 정보가 없으면 먼저 묻고 해당 Task와 대조합니다.

## 구조

```text
jinju-companion-bus/
├── backend/        # 민석: Backend
├── data/           # 현준: Data
├── mobile/         # 희원: Mobile; 추후 Platform과 책임 경계 조율
├── docs/           # 공통 협업 문서
├── AGENTS.md       # 기존 공통 규칙을 읽는 AI 진입점
├── CLAUDE.md       # 동일 규칙 참조
├── .env.example    # 현재는 설명 주석만; 실제 변수는 개발 Task에서 정의
├── .gitignore
└── README.md
```

`backend/`, `data/`, `mobile/`에는 빈 디렉터리를 Git에서 유지하는 `.gitkeep`만 있습니다. 현재 단계에서 별도 `platform/`, Framework 프로젝트, CI/CD, 실행 명령을 만들지 않습니다.

## 개발 시작 전 읽을 문서

AI는 [AGENTS.md](AGENTS.md)에서 시작하고 Claude는 [CLAUDE.md](CLAUDE.md)를 통해 같은 문서를 읽습니다. 최신 [실행 기획서](https://linear.app/minsdevs/document/00-10월-실행-기획서-처음-읽기와-바이브코딩-규칙-bdd8f6e6fc65), [명명·세션 기준](https://linear.app/minsdevs/document/01-명명-규칙ai-세션github파트-인계-8cf3f6a18d68), [Fibery Home](https://minsdevs.fibery.io/univ/180)을 함께 확인합니다.

1. [프로젝트 구조와 담당 영역](docs/PROJECT_STRUCTURE.md)
2. [Git 작업 순서와 PR 규칙](docs/GIT_WORKFLOW.md)
3. [Linear Task·Dependency·Cross-Part 운영](docs/LINEAR_WORKFLOW.md)
4. [공용 AI 계정의 작업자 식별과 작업 범위](docs/AI_WORKFLOW.md)

기본 흐름은 `Linear Task 확인 → 작업자 / Part 확인 → Dependency 확인 → Git 상태 확인 → main 최신화 → Task Branch → 작업 / 검증 → Diff / Commit / Push → PR / 본인 확인 / Merge → Linear Done`입니다. 다른 팀원 1명의 PR 검토는 필수가 아닙니다.

작업 중 범위 밖 문제가 발견되면 별도 Linear Issue로 기록합니다. 다른 Part 문제는 담당자에게 Issue와 Dependency로 전달합니다.
