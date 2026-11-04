# 진주동행버스

진주시 버스 이용자가 탑승 중 필요한 운행 정보를 확인하도록 돕는 팀 프로젝트입니다.

- GitHub 저장소: [minsdevs/jinju-companion-bus](https://github.com/minsdevs/jinju-companion-bus)
- Linear 프로젝트: [진주동행버스(전공종합설계PBL)](https://linear.app/minsdevs/project/진주동행버스전공종합설계pbl-af5971f02755)

## 현재 상태

**2026-10-31 기준 · 일정 연장:** 원래 10/31 종료 목표가 밀려 **11월 2주차(11/13 금)까지** 진행합니다. **11/06까지 개발을 끝내고 데모 최종본을 고정**한 뒤, **11/09~13에는 새 개발 없이 시연 영상·자료 정리·전달**만 합니다. 결정 근거와 이슈별 일정은 [MIN-75](https://linear.app/minsdevs/issue/MIN-75)에 있습니다.

- **완료 기준은 데모 수준입니다.** 실제 버스에 탑승해 실행할 필요는 없습니다. 재생/DEMO 데이터로 지도 → 정류장·버스 비교 → 목적지 → 탑승 → 하차 → 평가 흐름을 시연 영상으로 찍을 수 있으면 개발 완료로 봅니다. 시연에는 지도가 나와야 합니다.
- **실차 검증은 하지 않습니다.** 발표·보고 자료에는 "실차 미검증, 재생/DEMO 데이터 기반 시연"으로 표기하고, DEMO 결과를 LIVE 성공처럼 쓰지 않습니다.
- **희원 UI/UX 정리 추가 ([MIN-76](https://linear.app/minsdevs/issue/MIN-76)):** 현재 앱은 기능 검증용 화면(시험 버튼·내부 값·서버 주소 입력 노출)이라 11/02~04에 시연용 사용자 화면으로 정리합니다. 10/23 새 기능 중단의 예외로, 기존 기능의 화면 구성·문구만 바꿉니다.
- 두 OS 실기기 동시 검사·HTTPS staging·배포 rollback·RC 태그는 선택 항목입니다. 하지 않으면 미실행으로 기록합니다.
- **최근 실제 검사 기록 (10/28, [MIN-68](https://linear.app/minsdevs/issue/MIN-68)):** Backend 245/245, Data 124/124, Mobile 47/47·typecheck·웹 build 통과. Android/iOS 동일 후보 실기기·HTTPS staging·RC 태그는 미완료입니다.

실행 방법은 [Backend](backend/README.md)와 [Mobile](mobile/README.md), 최신 완료 조건과 상태는 Linear를 확인합니다.

## 제품 목표

아래는 제품이 지향하는 기능이며 현재 구현 완료 목록이 아닙니다.

- 도착 예정 버스 정보 제공
- 실제 운행과 승객 경험에 근거한 정보 제공
- 탑승 중 다음 정류장 안내

## 팀과 AI

| Part ID | 담당 | AI 도구 | 범위 |
| --- | --- | --- | --- |
| backend | 민석 | Claude | 서버와 저장소 |
| data | 현준 | GPT | 버스 원천 데이터 확인과 검증 자료 |
| mobile | 희원 | GPT | 모바일 화면과 앱 동작 |
| platform | 석환 | GPT + Claude + Kiro(필요 시) | 통합 검사, 설치, 수동 배포, 최종 전달 |

Platform은 10/26부터 통합 QA를 진행 중이며 11/06 데모 최종본 고정과 11/13 전달·백업 점검을 맡습니다. 다른 작업의 최신 담당·날짜·상태는 Linear에서 확인합니다.

## 2026년 11월 일정 (연장)

Linear 일정 스냅샷: **2026-10-31**. 날짜별 이슈 ID를 누르면 현재 완료 조건을 볼 수 있습니다. 일정이 변경되면 Linear가 우선합니다.

**매주 금요일 안에 본인의 해당 주 작업을 산출물·개별 검증·필요한 PR 병합·Linear 기록·인계까지 끝냅니다. 금요일 새로 할당된 task도 조회하고 당일 실행합니다.** 11월 주간 마감은 **11/06·11/13**입니다. 실제로 막힌 항목은 행동·담당·이유·재개 조건을 기존 이슈에 남기며 다른 팀원의 승인·회신을 완료 조건으로 요구하지 않습니다. 자세한 순서는 [금요일 마감 규칙](docs/LINEAR_WORKFLOW.md#금요일-주간-마감과-새-배정)을 따릅니다.

| 월 | 화 | 수 | 목 | 금 | 토 | 일 |
| --- | --- | --- | --- | --- | --- | --- |
| 2<br>[B·MIN-65](https://linear.app/minsdevs/issue/MIN-65)<br>[M·MIN-76](https://linear.app/minsdevs/issue/MIN-76) UI/UX<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>[D·MIN-66](https://linear.app/minsdevs/issue/MIN-66) 요청 시, \~11/06 | 3<br>[B·MIN-65](https://linear.app/minsdevs/issue/MIN-65)<br>[M·MIN-76](https://linear.app/minsdevs/issue/MIN-76) UI/UX<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68) | 4<br>[B·MIN-65](https://linear.app/minsdevs/issue/MIN-65)<br>[M·MIN-76](https://linear.app/minsdevs/issue/MIN-76) UI/UX<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>서버 오류 수정·UI/UX 정리 병합 | 5<br>[M·MIN-58](https://linear.app/minsdevs/issue/MIN-58)<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>정리된 화면으로 데모 흐름 확인·설치·리허설 녹화 | **6**<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>**개발 완료·데모 최종본 고정**<br>주간 마감 | 7 | 8 |
| 9<br>[B·MIN-69](https://linear.app/minsdevs/issue/MIN-69)<br>[M·MIN-71](https://linear.app/minsdevs/issue/MIN-71)<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72)<br>시연 영상 녹화 | 10<br>[B·MIN-69](https://linear.app/minsdevs/issue/MIN-69)<br>[M·MIN-71](https://linear.app/minsdevs/issue/MIN-71)<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72) | 11<br>[B·MIN-69](https://linear.app/minsdevs/issue/MIN-69)<br>[M·MIN-71](https://linear.app/minsdevs/issue/MIN-71)<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72) | 12<br>[B·MIN-69](https://linear.app/minsdevs/issue/MIN-69)<br>[M·MIN-71](https://linear.app/minsdevs/issue/MIN-71)<br>[D·MIN-70](https://linear.app/minsdevs/issue/MIN-70)<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72)<br>각자 자료 전달 | **13**<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72)<br>**자료·시연 영상·전달·백업 완료**<br>주간 마감 | 14 | 15 |

**표기:** B = Backend · 민석, D = Data · 현준, M = Mobile · 희원, P = Platform · 석환. MIN-66은 데이터 문제가 생길 때만 요청하는 조건부 지원(총 4시간 한도)입니다.

- **1주차 11/02~06 · 개발 마감:** 민석은 남은 서버 오류 수정과 데모용 서버·데이터 고정(11/04까지)을 맡습니다. 희원은 시연용 사용자 화면 정리(UI/UX, 11/04까지 병합) 후 11/05 정리된 화면으로 데모 흐름을 실제 버스 없이 확인합니다. 석환은 전체 검사 → 11/05 데모 설치·리허설 녹화 → 11/06 버전 고정을 맡습니다. 10/23 새 기능 중단은 유지하고, UI/UX 정리는 기존 기능의 화면 구성·문구에 한한 예외입니다.
- **2주차 11/09~13 · 자료 정리:** 새 개발은 없습니다. 희원은 고정 빌드로 시연 영상을 녹화하고, 민석·희원·현준은 11/12까지 각자 설명·기여·검증 자료를 석환에게 넘깁니다. 석환은 11/13에 산출물·링크·백업을 점검합니다.

**마일스톤:** 11/04 남은 오류 수정·UI/UX 정리 → 11/06 개발 완료·데모 최종본 고정 → 11/13 자료 정리·시연 영상·전달·백업 완료. 교수자 공식 제출 시각은 별도 확인합니다.

<details>
<summary>2026년 10월 일정 (완료 이력 · 10/10 스냅샷)</summary>

아래는 10월 계획 원본입니다. 10/29~31 칸의 MIN-70·71·72와 미완료였던 MIN-58·65·68은 2026-10-31 결정으로 위 11월 일정으로 옮겼습니다. 10/31 외부 제출 대응 여유일 규칙은 폐지했습니다.

| 월 | 화 | 수 | 목 | 금 | 토 | 일 |
| --- | --- | --- | --- | --- | --- | --- |
|  | **6**<br>[D·MIN-37](https://linear.app/minsdevs/issue/MIN-37)<br>[M·MIN-38](https://linear.app/minsdevs/issue/MIN-38) | 7<br>[D·MIN-39](https://linear.app/minsdevs/issue/MIN-39)<br>[M·MIN-41](https://linear.app/minsdevs/issue/MIN-41)<br>[M·MIN-42](https://linear.app/minsdevs/issue/MIN-42) | 8<br>[D·MIN-43](https://linear.app/minsdevs/issue/MIN-43)<br>[M·MIN-41](https://linear.app/minsdevs/issue/MIN-41)<br>[M·MIN-42](https://linear.app/minsdevs/issue/MIN-42) | 9<br>주간 마감·새 배정 실행 | 10 | 11 |
| 12<br>[D·MIN-44](https://linear.app/minsdevs/issue/MIN-44)<br>[M·MIN-46](https://linear.app/minsdevs/issue/MIN-46) | 13<br>[D·MIN-48](https://linear.app/minsdevs/issue/MIN-48)<br>[D·MIN-52](https://linear.app/minsdevs/issue/MIN-52)<br>[M·MIN-50](https://linear.app/minsdevs/issue/MIN-50)<br>[M·MIN-51](https://linear.app/minsdevs/issue/MIN-51) | 14<br>[D·MIN-52](https://linear.app/minsdevs/issue/MIN-52)<br>[D·MIN-56](https://linear.app/minsdevs/issue/MIN-56)<br>[M·MIN-50](https://linear.app/minsdevs/issue/MIN-50)<br>[M·MIN-51](https://linear.app/minsdevs/issue/MIN-51) | 15<br>[D·MIN-56](https://linear.app/minsdevs/issue/MIN-56)<br>[D·MIN-60](https://linear.app/minsdevs/issue/MIN-60)<br>[M·MIN-54](https://linear.app/minsdevs/issue/MIN-54) | 16<br>[D·MIN-60](https://linear.app/minsdevs/issue/MIN-60)<br>[D·MIN-63](https://linear.app/minsdevs/issue/MIN-63)<br>[M·MIN-54](https://linear.app/minsdevs/issue/MIN-54)<br>[M·MIN-55](https://linear.app/minsdevs/issue/MIN-55)<br>주간 마감·새 배정 실행 | 17 | 18 |
| 19<br>[D·MIN-66](https://linear.app/minsdevs/issue/MIN-66) 요청 시, 10/19–30<br>[M·MIN-58](https://linear.app/minsdevs/issue/MIN-58)<br>[M·MIN-59](https://linear.app/minsdevs/issue/MIN-59) | 20<br>[M·MIN-58](https://linear.app/minsdevs/issue/MIN-58)<br>[M·MIN-59](https://linear.app/minsdevs/issue/MIN-59) | 21<br>[M·MIN-62](https://linear.app/minsdevs/issue/MIN-62)<br>[M·MIN-64](https://linear.app/minsdevs/issue/MIN-64) | 22<br>[M·MIN-62](https://linear.app/minsdevs/issue/MIN-62)<br>[M·MIN-64](https://linear.app/minsdevs/issue/MIN-64) | 23<br>[M·MIN-62](https://linear.app/minsdevs/issue/MIN-62)<br>[M·MIN-64](https://linear.app/minsdevs/issue/MIN-64)<br>새 기능 중단·주간 마감·새 배정 실행 | 24 | 25 |
| 26<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>[M·MIN-67](https://linear.app/minsdevs/issue/MIN-67) | 27<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>[M·MIN-67](https://linear.app/minsdevs/issue/MIN-67) | 28<br>[P·MIN-68](https://linear.app/minsdevs/issue/MIN-68)<br>[M·MIN-67](https://linear.app/minsdevs/issue/MIN-67)<br>출시 후보 확인 | 29<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72)<br>[M·MIN-71](https://linear.app/minsdevs/issue/MIN-71) | 30<br>[P·MIN-72](https://linear.app/minsdevs/issue/MIN-72)<br>[M·MIN-71](https://linear.app/minsdevs/issue/MIN-71)<br>[D·MIN-70](https://linear.app/minsdevs/issue/MIN-70)<br>최종본 고정·전달·백업<br>주간 마감·새 배정 실행 | **31**<br>외부 제출 대응 여유 |  |

**표기:** D = Data · 현준, M = Mobile · 희원, P = Platform · 석환. MIN-66은 데이터 문제가 생길 때만 요청하는 조건부 지원입니다.

**10월 마일스톤:** 금요일 10/09·16·23·30 주간 마감과 새 배정 실행 → 10/23 새 기능 중단 → 10/26 전체 QA 시작 → 10/28 출시 후보 확인 → 10/30 최종본 고정·전달·백업 확인(→ 11월로 연장). 이번 주 검토 기간 10/05~11과 실제 완료 이력은 유지합니다.

</details>

## AI 작업 시작

팀원은 이름과 Part만 알려주면 됩니다. 예: **“나는 현준이고 data 파트야. 오늘 날짜 기준으로 Linear에서 내 할 일을 찾아 진행해.”**

AI는 새 작업마다 실제 작업자의 이름·Part를 확인하고, Asia/Seoul 기준 오늘 날짜와 Linear의 미완료 이슈를 조회합니다. 요청한 사람의 Part에 해당하는 이슈 중 날짜·우선순위·Dependency를 확인해 진행 가능한 작업 하나를 선택합니다. 이슈 ID를 사용자가 미리 알 필요는 없습니다. 선택한 이슈와 범위를 짧게 알린 뒤 이슈의 완료 조건에 따라 진행합니다. 대상이나 선행 조건이 불명확하면 추측하지 말고 상태와 막힌 이유를 보고합니다. 각 이슈 맨 위의 "2026-10-31 일정 변경" 섹션이 본문의 10월 날짜보다 우선합니다.

모든 Part는 매 작업 시작·재개 때 **기존 변경 보존 → 최신 main 받기 → 작업 Branch 생성·갱신**을 먼저 진행합니다. 새 작업은 최신 `origin/main`에서 시작하고, 기존 작업은 해당 Branch에 `origin/main`을 병합한 뒤 갱신된 지침을 읽습니다. [Git 작업 시작 절차](docs/GIT_WORKFLOW.md#작업-시작)에 따라 실제 반영 Commit을 확인·기록합니다.

저장소 변경은 기존 작업을 보존하고, 실제 수행한 확인과 미확인 항목을 구분합니다. 상세 순서는 [AGENTS.md](AGENTS.md)와 [AI 작업 흐름](docs/AI_WORKFLOW.md)을 따릅니다.

## 기준 문서

- [저장소 구조와 Part 경계](docs/PROJECT_STRUCTURE.md)
- [Linear 이슈 조회와 상태 규칙](docs/LINEAR_WORKFLOW.md)
- [Git, PR, Merge 흐름](docs/GIT_WORKFLOW.md)

Linear는 작업·담당·완료 조건·Dependency의 원본입니다. GitHub는 코드와 Branch·Commit·PR·Merge의 원본이며 GitHub Issues에 같은 작업을 중복 등록하지 않습니다. GitHub Actions는 이 저장소에서 사용하지 않습니다.
