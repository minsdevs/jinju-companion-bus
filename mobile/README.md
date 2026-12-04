# Mobile

진주동행버스 앱입니다. React Native와 Expo로 만들었고 Android·iPhone·웹에서 실행합니다. 담당은 배희원입니다.

<p>
  <img src="evidence/showcase-1-map.jpg" width="19%" alt="지도">
  <img src="evidence/showcase-3-buses.jpg" width="19%" alt="버스 비교">
  <img src="evidence/showcase-4-riding.jpg" width="19%" alt="탑승 중">
  <img src="evidence/showcase-5-live-pill.jpg" width="19%" alt="상단 표시">
  <img src="evidence/showcase-7-done.jpg" width="19%" alt="평가 완료">
</p>

## 기능

- 진주 지도와 주변 정류장, 내 위치 기준 거리 표시
- 출발 정류장 → 도착 정류장 → 버스 순서의 경로 찾기
- 버스 카드: 차량 번호, 도착 예정, 이동 정류장 수, 차량 평점
- `위치와 함께 탑승`, 탑승 중 다음 정류장·남은 정거장(5초마다 갱신)
- Android 탑승 중 상단 표시(진행 알림·상단 알약·1정거장 전 알림)
- 하차 후 별점과 사유 평가, 연결이 끊겨도 입력을 지키고 다시 보내기
- 앱을 다시 열면 진행 중 이용 복구

화면별 흐름은 [SCREEN_FLOW.md](SCREEN_FLOW.md), 시연 순서는 [USER_DEMO.md](USER_DEMO.md)에 있습니다.

## 기술

| 항목 | 버전·라이브러리 |
| --- | --- |
| 런타임 | Expo 57, React Native 0.86, React 19.2, TypeScript 5.9 |
| 지도 | `@mj-studio/react-native-naver-map` 2.9.1(NAVER Maps) |
| 위치·알림 | `expo-location`, `expo-notifications` |
| 저장 | `expo-secure-store`(설치 토큰·진행 중 이용) |
| 화면 | Pretendard 글꼴, `react-native-svg` 아이콘, 공통 디자인 컴포넌트(`src/ui.tsx`) |
| Android 모듈 | `modules/ride-live`(Kotlin): 탑승 중 진행 알림과 상단 표시 |
| API 타입 | `contracts/openapi.yaml`에서 생성한 `src/api.generated.ts` |

## 실행

Node 24와 pnpm 11을 씁니다. 서버는 [backend](../backend/README.md)에서 먼저 켭니다.

```bash
cd mobile
pnpm install --frozen-lockfile
EXPO_PUBLIC_API_URL=http://localhost:8080 pnpm web        # 웹
EXPO_PUBLIC_API_URL=http://10.0.2.2:8080 pnpm start --dev-client   # Android 에뮬레이터
```

| 환경 | 서버 주소 |
| --- | --- |
| Android 에뮬레이터 | `http://10.0.2.2:8080` |
| 실제 휴대폰 | 서버 PC의 같은 Wi-Fi 주소 또는 HTTPS 주소 |
| 웹 | `http://localhost:8080` |

지도 설정은 [MAPS_SETUP.md](MAPS_SETUP.md), iPhone 빌드는 [DEVICE_SETUP.md](DEVICE_SETUP.md)에 있습니다.

## 검사

```bash
pnpm run contract:generate   # API 타입 다시 만들기
pnpm run typecheck
pnpm test                    # 50개
pnpm run export:web
```

`scripts/verify-server.ts`, `verify-ride.ts`, `verify-notifications.ts`는 실제 서버에 앱의 서버 연결 코드(`src/serverClient.ts`)로 선택·복구·탑승·하차·평가·알림 토큰 흐름을 돌려 봅니다.

## 구조

| 경로 | 내용 |
| --- | --- |
| `App.tsx` | 앱 셸, 탭, 서버 모드 표시 |
| `src/ConnectedDemo.tsx` | 지도·경로 찾기·탑승·평가 화면 |
| `src/RideJourney.tsx` | 탑승 중 화면과 진행 표시 |
| `src/routePlan.ts` | 갈 수 있는 도착지와 버스 계산 |
| `src/serverClient.ts` | 서버 API 호출, 토큰·재시도 |
| `src/StopMap*.tsx`, `src/deviceLocation*.ts` | 지도와 위치 |
| `src/ui.tsx` | 디자인 토큰과 공통 컴포넌트 |
| `modules/ride-live/` | Android 탑승 상태 모듈 |
| `evidence/` | 화면 캡처와 빌드 기록 |

## 기록

| 문서 | 내용 |
| --- | --- |
| [MINT_UI.md](MINT_UI.md) | UI 변경 기록(민트 UI → 파스텔 UI → 경로 찾기 흐름) |
| [SERVER_SETUP.md](SERVER_SETUP.md) | 앱·서버 연결, 토큰, 입력 보존, 탑승 복구, 로컬 알림 |
| [ANDROID_CHECKS.md](ANDROID_CHECKS.md) | Android 빌드와 전체 흐름 검사 |
| [DEVICE_CHECKS.md](DEVICE_CHECKS.md) | iPhone 실기기 알림·권한·복구 검사 |
| [QA_CHECKS.md](QA_CHECKS.md) | 통합 QA에서 고친 문제 |
| [USABILITY_CHECKS.md](USABILITY_CHECKS.md) | 조회 실패 복구 개선 |
| [OPTIONAL_FEATURES.md](OPTIONAL_FEATURES.md) | 선택 기능 현황(상단 표시·NFC·원격 푸시) |
| [MIN74_HANDOFF.md](MIN74_HANDOFF.md) | 중간발표 준비 |
| [MIN71_HANDOFF.md](MIN71_HANDOFF.md) | 시연 영상·APK 전달 |
