# AI 작업 흐름

Backend의 민석은 주로 Claude를 사용합니다. Data의 현준, Mobile의 희원, Platform의 석환은 같은 ChatGPT / Codex 계정을 사용합니다. Linear 연결 계정이 민석이더라도 실제 요청자가 민석이라는 뜻은 아닙니다.

공용 Codex의 Linear는 민석 명의로 이미 연결돼 있습니다. 기존 연결을 유지하며 팀원별 개인 계정 재연결·연결 해제·새 계정 추가를 준비 절차로 요구하거나 실행하지 않습니다. 각 PC에서 플러그인이 표시되고 지정 이슈를 실제로 읽는지 확인합니다. 플러그인 미표시·추가 인증·접근 실패는 실제 오류와 PC 종류를 민석에게 전달하고 연결 설정을 임의로 바꾸지 않습니다. 현재 PC의 성공만으로 다른 PC의 설치·접근 완료를 추정하지 않습니다.

GitHub·Git·gh는 각자 본인 계정과 Commit 작성자를 사용합니다. 본인 Linear 계정은 브라우저 접근과 실제 담당자 배정에 사용하며 공용 AI의 연결 계정과 별개입니다. AI의 Linear 변경 작성자에는 연결 계정인 민석이 표시될 수 있으므로 결과에는 `실제 작업자: 이름 / 파트: Part ID / 작업: MIN 번호`를 남깁니다. 실제 담당자·라벨·본문 담당을 해당 팀원으로 유지하고 연결 계정 이름만 보고 민석으로 재배정하지 않습니다. 아직 초대되지 않은 담당 계정은 본문의 이름·파트를 유지하고 미연결임을 기록합니다.

기존 연결은 요청받은 진주동행버스 프로젝트·이슈 범위에서 사용합니다. 공용 AI 계정에 보이는 다른 프로젝트나 민석의 Fibery에 접근하지 않습니다.

세션 제목은 최신 [Linear 명명 기준](https://linear.app/minsdevs/document/01-명명-규칙ai-세션github파트-인계-8cf3f6a18d68)에 맞춥니다. 안내 세션은 `[진주동행버스][파트ID][이름]`, 실제 작업 세션은 `[진주동행버스][파트ID][이름][MIN-번호] 짧은 목표`입니다. Part ID는 `backend / data / mobile / platform`이며, 이번에만 `[진주동행버스][setup][민석][MIN-35] 초기 문서와 구조`를 사용합니다. 탑승 세션과 AI 작업 세션을 혼동하지 않습니다.

## 작업 요청 입력

```text
현재 작업자:
담당 Part: backend / data / mobile / platform (초기 작업만 setup)
Linear Task: 실제 ID 또는 URL
요청:
```

작업자는 현재 요청과 Task의 Assignee / 담당 라벨 / 본문 담당자 / Part를 함께 확인합니다. 서로 맞지 않거나 작업자가 불명확하면 확인이 필요한 지점을 알리고, 타인 명의의 Commit이나 재배정을 먼저 실행하지 않습니다. 연결 계정이 민석이라는 이유만으로 다른 팀원의 Linear 조회·생성·수정·상태 변경·전달 작업을 막지 않습니다. 실제 담당자는 정확히 기록합니다.

**공용 AI에서는 매 새 작업 / Task / 세션 시작 시 이름과 Part를 확인합니다.** 입력에 두 정보가 없으면 `이번 작업자는 누구이며 담당 Part는 무엇인가요?`를 먼저 묻습니다. 요청자가 이미 입력했다면 그 정보를 짧게 확인하고 같은 작업 도중 반복해서 묻지 않습니다. 사용자가 바뀌거나 Part가 변경되면 다시 확인합니다.

## AI의 시작 순서

팀원과 AI는 Linear·저장소에 공유된 최신 제품 결정을 읽습니다. Fibery는 민석만 관리하며 팀원 가입·읽기·수정을 요구하지 않습니다. 검증 결과와 결정 변경 요청은 Linear에 남기고 민석이 원문과 일정을 반영합니다. 공유 내용이 서로 다르면 차이와 필요한 결정을 기록하고 보이지 않는 원문을 추정하지 않습니다.

1. 매 새 작업 시작 시 실제 작업자와 Part를 묻거나 명시된 입력을 확인하고, Linear Task와 대조합니다.
2. Task 제목뿐 아니라 Description, Why, Acceptance Criteria, Dependency, Blocked By, Blocks, Expected Files, Shared Files, Decision / Notes를 읽습니다.
3. 기존 Task / Workflow / 라벨을 재사용하고 Task 범위와 착수 가능 여부를 판단합니다.
4. 저장소 경로, 기존 문서와 구조, Framework와 설정을 확인합니다. 아래 Git 정보를 확인합니다.

```sh
git branch --show-current
git status --short --branch
git remote -v
git config user.name
git config user.email
```

5. 변경 파일을 보존하고 main을 최신화한 뒤 실제 Task ID를 포함한 작업 Branch를 사용합니다.
6. 짧은 작업 계획을 세우고 기존 파일을 재사용해 최소 Diff로 작업합니다. 독립된 파일은 책임 경계와 Shared File 충돌을 확인한 후 병렬 처리할 수 있습니다.

Git Author가 실제 작업자와 다르면 보고하고 임의로 전역 설정을 바꾸지 않습니다. 원격 정보와 파일 내용에 Secret이 보일 가능성이 있으면 값을 출력하지 않습니다. API 키·Token·비밀번호·Private Key·서명 인증서는 채팅, 문서, Commit에 남기지 않습니다. 이미 추적된 Secret 의심 파일은 경로와 문제 여부만 보고하고 해당 담당 Part에 Linear로 기록합니다.

## 작업 범위와 전달

- 본격 개발 이후에는 Linear Task 없는 개발·분석·조사·검증·버그 수정·문서 수정·리팩터링·테스트·구조 변경을 시작하지 않습니다.
- `프로젝트 전체 수정`, `오류 전부 수정` 같은 요청은 구체적인 Task와 완료 조건으로 범위를 확인합니다.
- 현재 Task에 명확히 포함된 문제만 수정합니다. 독립 문제는 Linear에서 검색하고 없으면 새 Issue를 만들어 담당자와 Part를 기록합니다.
- 다른 Part 문제는 [Cross-Part 절차](LINEAR_WORKFLOW.md#cross-part-전달)로 전달합니다. 원래 Task가 맞으면 유지하고 보조 Issue를 별도로 만듭니다.
- 실제 `blocks / blocked by` 관계와 진행 가능 여부를 구분합니다. 상대 작업이 있어도 계속할 수 있으면 In Progress를 유지합니다.
- 중요한 기술 선택은 Decision / Notes나 별도 의사결정 Task에서 확인합니다. 미래 기능·기술스택·상세 아키텍처·일정을 AI가 임의로 확정하지 않습니다.
- Shared Files에 변경 예정 경로를 기록하고 겹치는 작업은 순서 / Dependency를 조율합니다. Conflict는 양쪽 변경 의도를 확인하고 해결합니다.

## 작업 완료

1. Task의 Test Method와 기존 검증을 실행하고 실제 결과 / 미검증 / 남은 문제를 구분합니다.
2. `git diff --check`, Diff, `git status`로 예상 파일만 변경했는지 확인합니다. Secret 의심 파일 내용은 출력하지 않습니다.
3. 검토한 파일만 Commit하고 본인 Branch에 Push하여 Linear ID와 링크를 포함한 PR을 만듭니다.
4. Linear에 결과, 검증, 남은 문제, 추가 Issue, Branch / PR, Cross-Part Issues, Blocked By / Blocks, Handoff Reason을 기록합니다.
5. 본인의 PR Diff·실제 검증 결과 확인과 main Merge, Acceptance Criteria 충족을 확인한 뒤 코드 Task를 Done으로 바꿉니다. 다른 팀원 1명의 PR 검토는 필수가 아닙니다. 로컬 작업 완료만으로 Done 처리하지 않습니다.

다른 Part의 전체 Task를 현재 부분 작업만으로 완료 처리하지 않습니다. 기존 초기 준비 Task의 범위에 계정 접근, 실기기 설치, 연동 검증이 포함돼 있으면 문서 생성만으로 그 Task를 Done으로 바꾸지 않습니다.

사용자에게는 변경 내용과 이유, 검증 결과, 남은 문제와 필요한 다음 단계를 간단히 보고합니다. Cross-Part Issue가 없으면 `없음`으로 명시합니다. 완료 Task는 삭제하지 않고 기록을 보존합니다.

## 이번 Initial Setup의 경계

이번에는 README, 기존 협업 문서 4개, 최소 `.gitignore`, 상위 디렉터리와 공통 규칙을 연결하는 `AGENTS.md` / `CLAUDE.md`, 주석만 있는 `.env.example`을 준비합니다. [초기 준비 Task MIN-35](https://linear.app/minsdevs/issue/MIN-35/p01-1006-github계정최소-개발-환경)의 남은 계정 접근·본인 확인·도구·기기 Acceptance Criteria를 확인합니다. 다른 팀원 1명의 PR 검토는 완료 조건에 포함하지 않습니다.

현재 초기 설정 실행자는 **민석**이며 마지막 주 통합 QA·배포 인수자는 **석환**입니다. 민석·희원은 10/06~30 개발/수정, 현준은 10/06~16 검증/인계 후 데이터 문제 요청만, 석환은 10/26~31 전체 검사/최종본/전달을 맡습니다. 앱 설치·일반 알림은 희원, 서버 발송·운영 데이터 연결은 민석이 담당합니다. 현재 Task의 담당·파일 범위를 확인하며 예전 파트 기억으로 native/알림 문제를 석환에게 자동 이관하지 않습니다.

Spring 계열 서버 / RN·Expo 앱 프로젝트, DB / ERD / API, BIS/TAGO 연동, 데이터 파이프라인, 알림 / Background / Live Activity, 로컬 검사 / Docker / 수동 배포는 이후 각 Linear Task에서 만듭니다. PR Template과 CODEOWNERS도 해당 Platform 작업에서 다룹니다. 기능 구현과 실제 환경변수 계약을 초기 문서 정합성 작업으로 앞당기지 않습니다.

GitHub Actions는 계정 실행 분 한도 소진으로 이 프로젝트에서 사용하지 않습니다. `.github/workflows/**` 생성·활성화, 유료 실행이나 다른 자동 CI 서비스로의 대체를 임의로 진행하지 않습니다. 기존 검사 명령을 로컬에서 직접 실행해 명령·버전·실제 결과를 기록하고, 배포는 Platform이 수동으로 진행합니다. 로컬 자동 테스트와 실기기 검증은 그대로 수행합니다.
