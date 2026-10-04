# AI 작업 시작

매 새 작업 / Task / 세션 시작 시 실제 이용자의 이름과 Part를 확인한다. 입력에 없으면 먼저 묻는다. 같은 작업 중 이미 확인한 정보는 반복해서 묻지 않는다. AI 로그인·연결된 Linear 계정·GitHub 계정만으로 실제 작업자를 추정하지 않는다.

이 저장소의 공통 규칙은 아래 기존 문서를 순서대로 읽고 따른다. Claude도 같은 기준을 사용한다.

1. [README](README.md)
2. [프로젝트 구조와 담당 영역](docs/PROJECT_STRUCTURE.md)
3. [Git 작업 흐름](docs/GIT_WORKFLOW.md)
4. [Linear 운영과 Cross-Part 전달](docs/LINEAR_WORKFLOW.md)
5. [AI 작업 흐름](docs/AI_WORKFLOW.md)

해당 Linear 이슈의 본문·완료 조건·선행 관계를 확인하고 Git 상태와 Author를 대조한 뒤 짧은 계획으로 시작한다. 기존 변경을 보존하고 현재 Task 범위만 최소 Diff로 수정한다. 실제 실행한 검증과 미실행을 구분해 결과·PR·남은 조건을 Linear에 기록한다.
