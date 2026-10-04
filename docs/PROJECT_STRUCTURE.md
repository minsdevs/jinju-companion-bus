# 프로젝트 구조

## 현재 저장소

```text
jinju-companion-bus/
├── backend/
│   └── .gitkeep
├── data/
│   └── .gitkeep
├── mobile/
│   └── .gitkeep
├── docs/
│   ├── PROJECT_STRUCTURE.md
│   ├── GIT_WORKFLOW.md
│   ├── LINEAR_WORKFLOW.md
│   └── AI_WORKFLOW.md
├── .gitignore
├── .env.example
├── AGENTS.md
├── CLAUDE.md
└── README.md
```

`.git/`는 로컬 Git 메타데이터이며 팀원이 수정하거나 커밋할 프로젝트 파일이 아닙니다.

## 이름과 표기

프로젝트명은 **진주동행버스**입니다. [명명·세션·협업 기준](https://linear.app/minsdevs/document/01-명명-규칙ai-세션github파트-인계-8cf3f6a18d68)의 고정 Part ID와 세션 형식을 사용합니다.

| 대상 | 표기 기준 |
| --- | --- |
| 프로젝트 / README | `진주동행버스` |
| 기존 Linear 프로젝트 | `진주동행버스(전공종합설계PBL)` 유지 |
| 저장소 / 로컬 프로젝트 폴더 | `jinju-companion-bus` |
| Part ID / 표시 이름 | `backend` / Backend · 민석, `data` / Data · 현준, `mobile` / Mobile · 희원, `platform` / Platform · 석환 |
| 공통 책임 | `Shared` — 둘 이상의 Part가 함께 검토 |
| 파트 안내 세션 | `[진주동행버스][파트ID][이름]` |
| 실제 작업 세션 | `[진주동행버스][파트ID][이름][MIN-번호] 짧은 목표` |
| 이번 초기 세션 | `[진주동행버스][setup][민석][MIN-35] 초기 문서와 구조` |
| Linear ID | 실제 발급된 `MIN-*` 사용; 제목의 B01 / D01 / M01 / P01은 작업명이며 Issue ID와 구분 |
| Branch / Commit / PR | 실제 Linear ID와 작업 목적을 연결 |

`setup`은 이번 초기 작업 모드이며 다섯 번째 개발 Part가 아닙니다. 초기 설정 실행자는 민석, 인계 후 Platform 책임자는 석환입니다. 초기 설정 실행으로 Part 담당을 변경하지 않습니다.

기존 파일을 재사용합니다. 프로젝트 문맥은 이 파일과 README가, 작업 흐름은 `GIT_WORKFLOW.md`, `LINEAR_WORKFLOW.md`, `AI_WORKFLOW.md`가 담당합니다. `AGENTS.md`와 `CLAUDE.md`는 이 문서들로 연결하는 진입점입니다. `.env.example`은 현재 주석만 있으며 실제 변수명은 해당 개발 Task에서 정의합니다. 개발용 세부 경로는 실제 Task에서 기존 구조를 확인하고 결정합니다.

API 계약 경로는 최신 Linear MIN-40과 실행 기획서에 맞춰 `contracts/openapi.yaml`로 통일합니다. 현재는 미작성이며 MIN-40에서 생성합니다. 제품 정책은 Fibery 결정과 Linear 실행 기획을 읽고, 실제 데이터·구조는 해당 검증 결과를 확인합니다.

제품의 탑승 세션이나 API·DB 식별자 같은 기술 용어는 이 문서에서 새로 정하지 않습니다. 기존 상세기획의 정의를 해당 Task에서 확인하고, 변경이 필요하면 Decision / Notes에 근거를 기록합니다.

## 담당 영역

| 경로 / 영역 | 담당 | 역할 |
| --- | --- | --- |
| `backend/` | Backend · 민석 | Spring 계열 서버. 버전·DB·API 세부 구조는 해당 Task에서 검증 |
| `data/` | Data · 현준 | 공공 API, BIS/TAGO 응답 검증, 수집·정규화 등 데이터 영역 |
| `mobile/` | Mobile · 희원 | RN/Expo 앱 화면, 사용자 흐름, 상태, API 연결 등 앱 영역 |
| 추후 native / build / release 관련 파일 | Platform · 석환 | 실제 Mobile/native 경로와 책임 경계 조율 |
| `docs/`, 루트 공통 파일 | Shared | 둘 이상의 Part가 공유하는 협업 문서와 설정 |

Platform은 별도 최상위 폴더보다 실제 Mobile/native/build 파일의 책임 영역을 가질 수 있습니다. `mobile/ios/**`, `mobile/android/**`, Expo/EAS 설정, 알림, Background, Live Activity, Dynamic Island, Foreground Service, Build, Release, 로컬 검사·수동 배포는 **향후 검토할 책임 영역의 예시**입니다. 현재 해당 파일·기능·기술 선택은 생성하거나 확정하지 않습니다. GitHub Actions와 `.github/workflows/**`는 이 프로젝트에서 사용하지 않습니다.

## 구조를 확장할 때

Platform은 10/06~08 최소 Development Build·환경 지원, 10/12~16 필요한 native·알림 기반 지원만 합니다(각 작업일 2시간). 10/19~23 실제 알림·실차 통합·Freeze, 10/26~30 전체 QA·로컬 검사·수동 staging 배포·빌드·RC·Release를 주도합니다. Backend/Data/Mobile은 마지막 주에 자기 파트 버그 수정·회귀·문서를 담당합니다. 초기 설정에서 기능 파일을 미리 만들지 않으며 GitHub Actions는 전 기간 사용하지 않습니다.

- Linear Task의 Description, Acceptance Criteria, Expected Files, Shared Files를 먼저 확인합니다.
- 기존 파일과 Framework, Package Manager를 우선 사용하고 최소 범위만 변경합니다.
- `src/features/...`, 도메인 계층, Shared Types 등 세부 구조를 개발 Task보다 먼저 만들지 않습니다.
- API 계약, DB 구조, Framework 전환, 차량 식별, 인증, Background 방식 등 중요한 결정은 Task의 Decision / Notes 또는 별도 의사결정 Task에 근거를 남깁니다.
- 다른 Part의 책임 영역을 수정해야 하는 문제는 [Cross-Part 절차](LINEAR_WORKFLOW.md#cross-part-전달)를 따릅니다.

현재는 실행 코드가 없으므로 Framework 설치, 빌드, API 호출, 실기기 동작은 검증하지 않았습니다.
