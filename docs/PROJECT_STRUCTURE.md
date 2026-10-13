# 저장소 구조와 담당 영역

## 현재 구조

| 경로 | 용도 |
| --- | --- |
| backend/ | Backend 작업 영역 |
| data/ | Data 코드·샘플과 이슈별 Markdown 작업 기록. 별도 data/docs/ 또는 docs/data/ 보관도 허용. [Data 안내](../data/README.md) 참고 |
| mobile/ | Mobile 작업 영역 |
| docs/ | 공통 안내와 협업 규칙, docs/data/의 Data 검증 기록 |
| AGENTS.md | AI 작업 시작 지침 |
| CLAUDE.md | AGENTS.md 참조 |
| .env.example | 예시 안내만 포함 |
| .gitignore | 제외 경로와 파일 |
| README.md | 프로젝트 개요와 팀 일정 |

2026-10-10 기준 backend/에는 실행 가능한 서버·DB migration과 계약 테스트, contracts/에는 OpenAPI v1, mobile/에는 RN/Expo DEMO가 있습니다. data/ 원천 검증 산출물은 담당 PR을 확인합니다. DEMO·계약 확정과 LIVE·실기기 구현 완료를 구분합니다.

## Part 책임

| Part ID | 담당 | 책임 |
| --- | --- | --- |
| backend | 민석 | 서버 동작과 저장 |
| data | 현준 | 원천 데이터 조사·검증·재현 가능한 샘플과 한계 전달 |
| mobile | 희원 | 앱 화면·상태·서버 연결·기기 동작 |
| platform | 석환 | 통합 확인·설치·수동 배포·최종 인수 점검 |
| Shared | 관련 Part | 여러 Part에 영향을 주는 문서와 계약 |

정확한 작업 범위와 담당은 최신 Linear 이슈에서 확인합니다. Platform은 여러 영역을 확인하는 역할이며 현재 저장소에 별도 platform/ 코드 디렉터리는 없습니다.

## 변경 경계

- 이슈의 Part·완료 조건·허용 파일에 맞춰 작업합니다. 기존 파일을 우선 재사용합니다.
- 공통 문서나 계약을 바꾸면 영향받는 Part와 조율하고 Linear에 변경 근거를 남깁니다.
- 다른 Part의 독립 작업이 필요하면 해당 담당자의 기존 Linear 이슈를 찾아 연결합니다. 담당 영역을 넘는 구현은 임의로 하지 않습니다.
- 실제 API·DB·Framework·환경 변수는 관련 이슈에서 근거와 검증 범위를 확인한 뒤 추가합니다. 비밀값은 저장소에 기록하지 않습니다.
