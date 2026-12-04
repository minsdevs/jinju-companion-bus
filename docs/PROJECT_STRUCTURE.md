# 저장소 구조와 담당 영역

## 구조

| 경로 | 내용 |
| --- | --- |
| `backend/` | Spring Boot 서버, DB migration, 계약·API 테스트, 서버 문서 |
| `mobile/` | React Native/Expo 앱, Android 탑승 상태 모듈(`modules/ride-live`), 화면 캡처(`evidence/`) |
| `data/` | 공공 API 수집·검증 도구(Python), 노선·정류장 seed, 시험용 fixture |
| `contracts/openapi.yaml` | 앱과 서버가 함께 쓰는 API 계약 |
| `docs/` | 협업 규칙, 데이터 검증 기록(`docs/data/`), 최종 시연 빌드 정리 |
| `AGENTS.md`, `CLAUDE.md` | AI 개발 도구가 작업을 시작할 때 읽는 지침 |
| `README.md` | 프로젝트 소개 |

## 담당

| Part | 담당 | 범위 |
| --- | --- | --- |
| backend | 채민석 | 서버 동작, DB, API 계약 |
| data | 김현준 | 공공 API 조사·검증, 노선·정류장 데이터, 실시간 연동 |
| mobile | 배희원 | 앱 화면, 상태 관리, 서버 연결, 기기 동작 |
| platform | 성석환 | 통합 검사, 설치, 배포, 최종 산출물 점검 |

작업 범위와 담당은 Linear 이슈에 적습니다. Platform은 여러 영역을 함께 확인하는 역할이라 별도 코드 폴더가 없습니다.

## 변경 규칙

- 이슈에 적힌 Part와 파일 범위 안에서 작업하고, 기존 파일을 먼저 고칩니다.
- 공통 문서나 API 계약을 바꾸면 영향받는 Part 담당자와 맞추고 Linear에 근거를 남깁니다.
- 다른 Part의 작업이 필요하면 그 담당자의 Linear 이슈에 연결합니다.
- 인증키와 비밀번호는 저장소에 넣지 않고 실행 환경에만 둡니다.
