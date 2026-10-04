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
| Linear ID | 실제 발급된 `MIN-*`만 작업 추적에 사용. 제목은 담당·기간·쉬운 작업명으로 표시 |
| Branch / Commit / PR | 실제 Linear ID와 작업 목적을 연결 |

`setup`은 이번 초기 작업 모드이며 다섯 번째 개발 Part가 아닙니다. 초기 설정 실행자는 민석, 인계 후 Platform 책임자는 석환입니다. 초기 설정 실행으로 Part 담당을 변경하지 않습니다.

기존 파일을 재사용합니다. 프로젝트 문맥은 이 파일과 README가, 작업 흐름은 `GIT_WORKFLOW.md`, `LINEAR_WORKFLOW.md`, `AI_WORKFLOW.md`가 담당합니다. `AGENTS.md`와 `CLAUDE.md`는 이 문서들로 연결하는 진입점입니다. `.env.example`은 현재 주석만 있으며 실제 변수명은 해당 개발 Task에서 정의합니다. 개발용 세부 경로는 실제 Task에서 기존 구조를 확인하고 결정합니다.

API 계약 경로는 최신 Linear MIN-40과 실행 기획서에 맞춰 `contracts/openapi.yaml`로 통일합니다. 현재는 미작성이며 MIN-40에서 생성합니다. 팀원은 민석이 Linear에 공유한 최신 제품 정책과 실행 기획을 읽고, 실제 데이터·구조는 해당 검증 결과를 확인합니다. Fibery 원문은 민석만 관리합니다.

제품의 탑승 세션이나 API·DB 식별자 같은 기술 용어는 이 문서에서 새로 정하지 않습니다. 기존 상세기획의 정의를 해당 Task에서 확인하고, 변경이 필요하면 Decision / Notes에 근거를 기록합니다.

## 담당 영역

| 경로 / 영역 | 담당 | 역할 |
| --- | --- | --- |
| `backend/` | Backend · 민석 | Spring 서버·DB·운영 원천 연결·매칭·정류장 계산·평가·서버 알림. 실제 구조는 검증 결과에 따라 결정 |
| `data/` | Data · 현준 | 첫 2주 공공 API·GPS·계산 검증 도구, 정상/실패 샘플·재현법·한계. 운영 적용 코드는 민석에게 인계 |
| `mobile/` | Mobile · 희원 | RN/Expo 화면·상태·서버 연결·기기 설치 준비·앱 설정·일반 알림 |
| 최종 설치 / QA / 수동 배포 관련 파일 | Platform · 석환 | 마지막 주 전체 검사·오류 재확인·빌드·배포·복구·최종본 전달 |
| `docs/`, 루트 공통 파일 | Shared | 둘 이상의 Part가 공유하는 협업 문서와 설정 |

앱의 OS 설정·권한·일반 알림 구현은 희원, 서버 발송은 민석이 담당합니다. 석환은 마지막 주 설치·전체 시험·수동 배포를 맡고 기능 오류를 해당 담당에게 넘깁니다. 상단 표시/NFC 같은 선택 기능은 기본 흐름 통과 때만 희원이 10/23 전 기존 배정 안에서 최대4시간 시험하며, 미완성이면 끕니다. 현재 기능 파일·세부 경로·기술 선택을 미리 만들거나 확정하지 않습니다. GitHub Actions와 `.github/workflows/**`는 사용하지 않습니다.

## 구조를 확장할 때

민석·희원은 10/06~30 개발·수정에 참여합니다. 현준은 10/06~16 검증·샘플·재현법·제한을 넘기고, 이후 데이터 문제 요청 때만 지원합니다. 석환은 10/26~31 전체 QA·설치·재검사·수동 배포·최종본·전달 점검에 집중하며 초반 정기 배정은 없습니다. 희원이 10/08 설치·서명·알림 준비를 확인해 마지막 주의 막힘을 줄입니다. 10/23 새 기능 중단 후 민석·희원은 오류 수정과 기존 기능 재검사, 현준은 데이터 원인 요청만 담당합니다. 초기 설정에서 기능 파일을 미리 만들지 않으며 Actions는 사용하지 않습니다.

- Linear Task의 Description, Acceptance Criteria, Expected Files, Shared Files를 먼저 확인합니다.
- 기존 파일과 Framework, Package Manager를 우선 사용하고 최소 범위만 변경합니다.
- `src/features/...`, 도메인 계층, Shared Types 등 세부 구조를 개발 Task보다 먼저 만들지 않습니다.
- API 계약, DB 구조, Framework 전환, 차량 식별, 인증, Background 방식 등 중요한 결정은 Task의 Decision / Notes 또는 별도 의사결정 Task에 근거를 남깁니다.
- 다른 Part의 책임 영역을 수정해야 하는 문제는 [Cross-Part 절차](LINEAR_WORKFLOW.md#cross-part-전달)를 따릅니다.

현재는 실행 코드가 없으므로 Framework 설치, 빌드, API 호출, 실기기 동작은 검증하지 않았습니다.
