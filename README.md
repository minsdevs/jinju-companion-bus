# 진주동행버스

승객 평점으로 진주 시내버스의 난폭운전 차량을 줄이는 버스 앱입니다. 정류장 찾기부터 하차 안내, 탄 차량 평가까지 한 앱에서 이어집니다.
경상국립대학교 2026학년도 2학기 전공종합설계PBL1 4I조 프로젝트입니다.

| 지도에서 출발 정류장 | 도착 정류장 고르기 | 버스 비교 | 탑승 중 안내 |
| :---: | :---: | :---: | :---: |
| <img src="mobile/evidence/showcase-1-map.jpg" width="200" alt="지도와 주변 정류장"> | <img src="mobile/evidence/showcase-2-destination.jpg" width="200" alt="도착 정류장 선택"> | <img src="mobile/evidence/showcase-3-buses.jpg" width="200" alt="버스 비교"> | <img src="mobile/evidence/showcase-4-riding.jpg" width="200" alt="탑승 중 안내"> |
| **다른 앱 위 상단 표시** | **하차 후 평가** | **평가 완료** | |
| <img src="mobile/evidence/showcase-5-live-pill.jpg" width="200" alt="탑승 중 상단 표시"> | <img src="mobile/evidence/showcase-6-rating.jpg" width="200" alt="평가"> | <img src="mobile/evidence/showcase-7-done.jpg" width="200" alt="평가 완료"> | |

<sub>12/4 진주시 실시간 버스 데이터(LIVE)로 촬영한 시연 영상의 화면입니다. 210번, 개양오거리 → 연암공과대학교.</sub>

## 바로 보기

| 자료 | 링크 |
| --- | --- |
| 실차 시연 영상(12/4, 85초) | [live-demo-2026-12-04.mp4](docs/demo/live-demo-2026-12-04.mp4) |
| 작업 기록(완료한 작업 49개) | [docs/WORK_LOG.md](docs/WORK_LOG.md) |
| 병합된 PR 77건 | [Pull requests](https://github.com/minsdevs/jinju-companion-bus/pulls?q=is%3Apr+is%3Amerged) |
| 커밋 기록 | [main 커밋](https://github.com/minsdevs/jinju-companion-bus/commits/main) |
| 최종 시연 빌드 변경 정리 | [docs/live-demo-changes.md](docs/live-demo-changes.md) |

## 왜 만들었나

진주 시내버스를 타다 보면 문이 닫히자마자 출발하거나 급출발·급정거가 잦은 차량을 만납니다. 그런데 그 경험을 어느 차량의 일로 남길 방법이 없고, 기존 버스 앱은 "몇 분 뒤 도착"까지만 알려 줍니다. 급정거는 임산부·노약자처럼 서서 버티기 어려운 승객에게 특히 위험합니다.

진주동행버스는 탄 차량을 차량 번호로 확정하고, 내린 뒤 그 차량을 평가하게 합니다. 평점은 차량별로 모여 난폭운전 차량을 드러내고, 임산부·노약자를 비롯한 다음 승객이 안전하게 운전하는 버스를 고르는 데 쓰입니다. 탑승 중에는 남은 정거장과 하차 알림으로 내릴 때까지 함께 갑니다.

## 주요 기능

| 기능 | 설명 |
| --- | --- |
| 지도에서 정류장 찾기 | 진주 지도에서 주변 정류장을 보여 주고, 내 위치에서의 거리를 `550m`·`3.5km`로 표시합니다. 지도를 움직이면 그 지역 정류장으로 바뀝니다. |
| 도착지부터 고르기 | 출발 정류장 → 도착 정류장 → 버스 순서로 고릅니다. 도착지를 정하면 그곳으로 가는 버스만 보이고, 방면은 자동으로 정해집니다. |
| 버스 비교 | 차량 번호, 도착 예정 시간, 이동할 정류장 수, 차량 평점을 한 카드에 보여 줍니다. |
| 탑승 확인 | `위치와 함께 탑승`을 누르면 휴대폰 위치와 정류장 위치를 함께 확인하고, 진주시 도착 정보의 차량 번호로 탄 차량을 확정합니다. |
| 탑승 중 안내 | 다음 정류장과 남은 정거장 수를 5초마다 갱신합니다. Android에서는 다른 앱을 쓰는 중에도 화면 위쪽에 남은 정거장을 띄웁니다. |
| 하차 알림 | 내릴 곳 2정거장 전과 1정거장 전에 알림을 보냅니다. |
| 차량 평가 | 내린 뒤 1~5점을 매기고, 낮은 점수는 친절·청결·안전운전·안내·기타 중에서 이유를 고릅니다. 평점은 최근 평가에 가중치를 둔 방식으로 차량별로 집계합니다. |

## 시연 흐름

1. 앱을 열면 진주 지도와 주변 정류장이 나옵니다.
2. 출발 정류장을 고르고, 도착 정류장을 고릅니다.
3. 그 구간을 지나는 버스 중 하나를 골라 `위치와 함께 탑승`을 누릅니다.
4. 탑승 중 화면과 상단 표시에서 다음 정류장과 남은 정거장을 확인합니다.
5. 하차 알림을 받고 `내렸어요`를 누릅니다.
6. 별점과 이유를 남기면 차량 평점에 반영됩니다.

## 시스템 구성

```text
 ┌──────────────┐   HTTPS   ┌───────────────────┐       ┌────────────────────────┐
 │ 모바일 앱      │ ────────▶ │ 백엔드 서버          │ ────▶ │ 진주시 버스정보 API       │
 │ React Native │ ◀──────── │ Spring Boot       │       │ (도착 예정·차량 번호)     │
 │ Expo         │   푸시     │                   │ ────▶ │ 국토교통부 TAGO API      │
 │ 네이버 지도     │           │                   │       │ (버스 위치)             │
 └──────────────┘           └─────────┬─────────┘       └────────────────────────┘
                                      │
                             ┌────────▼────────┐
                             │ PostgreSQL       │
                             │ 노선·정류장·이용·평가 │
                             └─────────────────┘
```

- **도착 정보:** 진주시 도착 API의 남은 시간과 차량 번호를 받아 정류장별 도착 예정 버스를 만듭니다.
- **진행 정보:** TAGO 버스위치정보로 차량이 지나간 정류장을 찾고, 도착지 도착 예정 정보와 휴대폰 위치를 함께 맞춰 남은 정거장을 계산합니다. TAGO 정류소 코드는 우리 정류장 ID와 같은 체계여서 정류장 1,985곳을 모두 바로 연결했습니다.
- **데이터:** 진주시 노선 207개 계통과 정류장 1,985곳을 DB에 넣어 시내 전체에서 동작합니다.
- **응답 속도:** 노선 목록 예열, 버스 위치 5초 캐시, 탑승 직후 백그라운드 예열로 진행 조회 12~19ms, 탑승 응답 94ms를 기록했습니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 모바일 | React Native 0.86, Expo 57, TypeScript, 네이버 지도 SDK, expo-location, expo-notifications, Android 탑승 상태 모듈(Kotlin) |
| 서버 | Java 21, Spring Boot, PostgreSQL, Flyway, OpenAPI 3 계약 |
| 데이터 | Python 수집·검증 도구, 진주시 버스정보 API, 국토교통부 TAGO API |
| 협업 | GitHub(브랜치·PR), Linear(작업·일정 관리), Claude Code·Codex(AI 개발 도구) |

## 팀

| 이름 | 역할 | 맡은 일 |
| --- | --- | --- |
| 채민석 | 서버·프로젝트 관리 | 저장소와 작업 규칙, DB·API 설계, 설치 토큰 인증, 정류장·도착·탑승·평가·하차 알림 서버, 시연용 UI 개편과 Android 탑승 중 상단 표시 |
| 배희원 | 모바일 앱 | 화면 흐름 설계, React Native 앱, 네이버 지도, 탑승·하차·평가 화면, 로컬 알림, iPhone·Android 빌드, 시연 영상 |
| 김현준 | 버스 데이터 | 진주시·TAGO 공공 API 조사, 차량 식별과 도착 매칭 검증, 평가 정책 검증, 실시간 도착·TAGO 진행 정보 연동, 경로 찾기 흐름 재구성, 진주 전체 노선 데이터 |
| 성석환 | 통합 검사·배포 | Windows 검사 환경, 통합 QA, 설치 설정 수정, Android 설치와 시연 리허설, 최종본 고정과 산출물 백업 |

작업은 팀 Linear에서 이슈 단위로 관리했고, 완료한 작업 목록은 [작업 기록](docs/WORK_LOG.md)에 옮겨 두었습니다.

## 진행 일정

| 기간 | 내용 |
| --- | --- |
| 9월 | 주제 선정, 제안서, 화면 시안 |
| 10/6~10/16 | DB·API 설계, 공공 API 조사, 앱 기본 화면, 탑승·평가·하차 알림 서버 |
| 10/19~10/28 | 실제 노선 데이터 연결, 보안·오류 점검, 통합 QA, 중간발표 |
| 11/2~11/16 | 사용자 화면 정리, 시연 서버 고정, 민트 UI, 시연 영상, 인계 문서 |
| 12/1~12/4 | 파스텔 UI 개편, Android 탑승 중 상단 표시, 실시간 데이터(LIVE) 시연 빌드 |
| 12/9 | 최종발표 |

## 저장소 구조

| 경로 | 내용 |
| --- | --- |
| [`backend/`](backend/README.md) | Spring Boot 서버, DB migration, API 테스트 |
| [`mobile/`](mobile/README.md) | React Native/Expo 앱, Android 탑승 상태 모듈, 화면 캡처 |
| [`data/`](data/README.md) | 공공 API 수집·검증 도구, 노선·정류장 seed |
| [`contracts/openapi.yaml`](contracts/openapi.yaml) | 앱과 서버가 함께 쓰는 API 계약 |
| [`docs/`](docs/PROJECT_STRUCTURE.md) | 협업 규칙, 데이터 검증 기록, 최종 시연 빌드 정리 |

## 실행 방법

서버는 Docker가 켜진 상태에서 실행합니다. 임시 DB와 시연 데이터가 함께 올라옵니다.

```bash
cd backend
./gradlew test          # 서버 테스트
./gradlew bootTestRun   # http://localhost:8080
```

앱은 Node 24와 pnpm 11로 실행합니다.

```bash
cd mobile
pnpm install --frozen-lockfile
EXPO_PUBLIC_API_URL=http://localhost:8080 pnpm web
```

실시간 데이터로 실행하는 방법과 설정은 [백엔드 안내](backend/README.md#실시간-데이터로-실행)에, Android·iPhone 설치는 [모바일 안내](mobile/README.md)에 있습니다.

## 문서

- [최종 시연 빌드 변경 정리](docs/live-demo-changes.md)
- [화면 흐름](mobile/SCREEN_FLOW.md)
- [API 계약 안내](backend/docs/API_CONTRACT.md) · [DB 구조](backend/docs/ERD.md) · [서버 설계 설명](backend/docs/HANDOVER.md)
- [데이터 검증 기록](data/README.md)
- [협업 규칙](docs/LINEAR_WORKFLOW.md) · [Git 작업 흐름](docs/GIT_WORKFLOW.md) · [AI 작업 흐름](docs/AI_WORKFLOW.md)
