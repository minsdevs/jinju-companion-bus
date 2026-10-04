# AI 작업 시작

매 새 작업 / Task / 세션 시작 시 실제 이용자의 이름과 Part를 확인한다. 입력에 없으면 먼저 묻는다. 같은 작업 중 이미 확인한 정보는 반복해서 묻지 않는다. AI 로그인·연결된 Linear 계정·GitHub 계정만으로 실제 작업자를 추정하지 않는다.

이 저장소의 공통 규칙은 아래 기존 문서를 순서대로 읽고 따른다. Claude도 같은 기준을 사용한다.

1. [README](README.md)
2. [프로젝트 구조와 담당 영역](docs/PROJECT_STRUCTURE.md)
3. [Git 작업 흐름](docs/GIT_WORKFLOW.md)
4. [Linear 운영과 Cross-Part 전달](docs/LINEAR_WORKFLOW.md)
5. [AI 작업 흐름](docs/AI_WORKFLOW.md)

이름·Part만 주어지면 Linear 파트 안내(민석/backend MIN-31, 현준/data MIN-32, 희원/mobile MIN-33, 석환/platform MIN-34)에서 현재 한국 날짜·진행 상태·우선순위·선행 결과로 오늘 진행할 기존 실행 이슈 한 개를 찾는다. MIN 번호나 긴 지시문을 먼저 입력하도록 요구하지 않는다. 개발 시작 전에는 접근 준비만 하며 석환의 정기 작업은 10/26부터다.

해당 Linear 이슈의 본문·완료 조건·선행 관계를 확인하고 Git 상태와 Author를 대조한 뒤 선택한 MIN 번호·할 일·검증 방법을 짧게 설명하고 시작한다. 기존 변경을 보존하고 현재 Task 범위만 최소 Diff로 수정한다. 이미 사용 가능한 Linear 연결로 요청받은 프로젝트·이슈의 진행 상태·결과·PR·남은 조건을 기록하며 일반적인 기록 수정마다 민석의 별도 승인을 요구하지 않는다. 실제 실행한 검증과 미실행을 구분하고 완료 조건·main 반영 확인 전에는 Done 처리하지 않는다.
