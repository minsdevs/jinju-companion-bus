# 진주동행버스

진주시 버스 이용 경험을 개선하기 위한 팀 프로젝트입니다.

[GitHub 저장소](https://github.com/minsdevs/jinju-companion-bus)는 비공개로 시작합니다. 팀원은 각자의 GitHub 계정으로 초대받아 접근합니다.

## 현재 상태

**Initial Setup** — 협업 문서와 상위 디렉터리만 준비했습니다. 실행 가능한 앱, 서버, 데이터 파이프라인은 아직 없습니다. 기술스택과 세부 설계는 해당 Linear Task에서 확인하고 결정합니다.

본격 개발은 **2026년 10월 6일 시작 예정**입니다. 확정 일정과 세부 범위는 이후 Linear 상세기획과 각 Task를 확인하며, 현재 문서에서 별도 일정표를 확정하지 않습니다.

제품이 지향하는 목적은 다음과 같습니다. 아래 항목은 구현 완료 목록이 아닙니다.

- 도착 예정 차량 정보 제공
- 최근 운행 및 승객 경험에 기반한 정보 제공
- 탑승 중 다음 정류장 관련 정보 제공

## 팀과 도구

| 팀원 | Part | 주요 AI |
| --- | --- | --- |
| 민석 | Backend | Claude |
| 현준 | Data | 공용 ChatGPT / Codex |
| 희원 | Mobile | 공용 ChatGPT / Codex |
| 석환 | Platform | 공용 ChatGPT / Codex |

- **Linear**: 모든 개발·조사·검증·문서·버그·의사결정·Blocker·Dependency의 Source of Truth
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
├── .gitignore
└── README.md
```

`backend/`, `data/`, `mobile/`에는 빈 디렉터리를 Git에서 유지하는 `.gitkeep`만 있습니다. 현재 단계에서 별도 `platform/`, Framework 프로젝트, CI/CD, 실행 명령을 만들지 않습니다.

## 개발 시작 전 읽을 문서

1. [프로젝트 구조와 담당 영역](docs/PROJECT_STRUCTURE.md)
2. [Git 작업 순서와 PR 규칙](docs/GIT_WORKFLOW.md)
3. [Linear Task·Dependency·Cross-Part 운영](docs/LINEAR_WORKFLOW.md)
4. [공용 AI 계정의 작업자 식별과 작업 범위](docs/AI_WORKFLOW.md)

기본 흐름은 `Linear Task 확인 → 작업자 / Part 확인 → Dependency 확인 → Git 상태 확인 → main 최신화 → Task Branch → 작업 / 검증 → Diff / Commit / Push → PR / Review / Merge → Linear Done`입니다.

작업 중 범위 밖 문제가 발견되면 별도 Linear Issue로 기록합니다. 다른 Part 문제는 담당자에게 Issue와 Dependency로 전달합니다.
