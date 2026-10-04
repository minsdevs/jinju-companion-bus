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
└── README.md
```

`.git/`는 로컬 Git 메타데이터이며 팀원이 수정하거나 커밋할 프로젝트 파일이 아닙니다.

## 이름과 표기

이전 기획·검증 대화와 현재 Linear 프로젝트에 맞춰 사람이 읽는 이름은 **진주동행버스**로 통일합니다.

| 대상 | 표기 기준 |
| --- | --- |
| 프로젝트 / README | `진주동행버스` |
| 기존 Linear 프로젝트 | `진주동행버스(전공종합설계PBL)` 유지 |
| 저장소 / 로컬 프로젝트 폴더 | `jinju-companion-bus` |
| 프로젝트 관련 AI 대화 제목 | `진주동행버스 <작업 목적>` — 이번 대화는 `진주동행버스 초기 세팅` |
| Part | `Backend`, `Data`, `Mobile`, `Platform`, `Shared` |
| Linear ID | 실제 발급된 `MIN-*` 사용; 제목의 B01 / D01 / M01 / P01은 작업명이며 Issue ID와 구분 |
| Branch / Commit / PR | 실제 Linear ID와 작업 목적을 연결 |

제품의 탑승 세션이나 API·DB 식별자 같은 기술 용어는 이 문서에서 새로 정하지 않습니다. 기존 상세기획의 정의를 해당 Task에서 확인하고, 변경이 필요하면 Decision / Notes에 근거를 기록합니다.

## 담당 영역

| 경로 / 영역 | 담당 | 역할 |
| --- | --- | --- |
| `backend/` | 민석 / Backend | 서버 영역. Framework·DB·API 세부 구조는 해당 Task에서 결정 |
| `data/` | 현준 / Data | 공공 API, BIS/TAGO 응답 검증, 수집·정규화 등 데이터 영역 |
| `mobile/` | 희원 / Mobile | 앱 화면, 사용자 흐름, 상태, API 연결 등 앱 영역 |
| 추후 native / build / release 관련 파일 | 석환 / Platform | Mobile 기술구조 결정 후 실제 경로와 책임 경계 조율 |
| `docs/`, 루트 공통 파일 | Shared | 둘 이상의 Part가 공유하는 협업 문서와 설정 |

Platform은 별도 최상위 폴더보다 실제 Mobile/native/build 파일의 책임 영역을 가질 수 있습니다. `mobile/ios/**`, `mobile/android/**`, Expo/EAS 설정, 알림, Background, Live Activity, Dynamic Island, Foreground Service, Build, Release, CI/CD는 **향후 검토할 책임 영역의 예시**입니다. 현재 해당 파일·기능·기술 선택은 생성하거나 확정하지 않습니다.

## 구조를 확장할 때

- Linear Task의 Description, Acceptance Criteria, Expected Files, Shared Files를 먼저 확인합니다.
- 기존 파일과 Framework, Package Manager를 우선 사용하고 최소 범위만 변경합니다.
- `src/features/...`, 도메인 계층, Shared Types 등 세부 구조를 개발 Task보다 먼저 만들지 않습니다.
- API 계약, DB 구조, Framework 전환, 차량 식별, 인증, Background 방식 등 중요한 결정은 Task의 Decision / Notes 또는 별도 의사결정 Task에 근거를 남깁니다.
- 다른 Part의 책임 영역을 수정해야 하는 문제는 [Cross-Part 절차](LINEAR_WORKFLOW.md#cross-part-전달)를 따릅니다.

현재는 실행 코드가 없으므로 Framework 설치, 빌드, API 호출, 실기기 동작은 검증하지 않았습니다.
