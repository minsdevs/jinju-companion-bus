# MIN-73 Android 빌드·검증 · 2026-10-24

희원/mobile 요청, Codex AI 실행. 실제 Android 휴대폰이 없어 이슈에 허용된 로컬 에뮬레이터를 사용한다. 실제 기기·실차·원격 푸시 성공을 주장하지 않는다. 시작 main `9f4ec32`.

## 실행 환경

- Mac ARM64 / 메모리 8GB, Java21(OpenJDK 21.0.12.1), 최종 검사 Node24.22.1, pnpm11.25.0.
- Expo57.0.27 / React19.2.3 / RN0.86.3 / 앱0.0.1(1).
- Android package `com.minsdevs.jinjucompanionbus.demo`, minSdk24, compile/target36, build-tools36.0.0, NDK27.1.12297006.
- Android SDK Command-line tools12.0 공식 ZIP SHA256 `7bc5c72ba0275c80a8f19684fb92793b83a6b5c94d4d179fc5988930282d7e64`.
- API36 Google APIs ARM64: 빌드·설치·첫 화면은 실행했지만 입력 서비스가 멈춰 전체 흐름 판정에서 제외. 소프트웨어 그래픽으로 부팅 재시도했고 API35 AOSP ARM64로 시험 환경을 바꿨다. 화면 밀도를 실행 중 변경하면 접근성/입력 읽기가 멈춰 고정 설정으로 재부팅했다. 실패한 접근성 dump의 과거 XML은 근거로 사용하지 않는다.
- 사용 중 환경: API35 AOSP ARM64, 720×1280/밀도320(360dp), swiftshader/Vulkan 비활성, 실제 기기가 아님.
- 서버: 같은 main의 기존 `backend/gradlew bootTestRun`, Java21·일회용 PostgreSQL Docker, DEMO. 서버 코드·원격 배포·DB 계약 변경 없음.

## 재현 명령

SDK는 이 실행에서 `/private/tmp/min73-sdk`, AVD는 `/private/tmp/min73-avd`에 설치했다. 임시 폴더라 다른 PC/재부팅 후에는 본인 SDK 경로로 준비한다. 공식 무료 SDK와 로컬 빌드만 사용했으며 Play Store·유료 클라우드 빌드는 사용하지 않았다.

```sh
cd mobile
# Java21, Node/pnpm, ANDROID_HOME을 본인 경로로 설정
pnpm install --frozen-lockfile
pnpm exec expo prebuild --platform android --no-install
cd android
./gradlew :app:assembleDebug -PreactNativeArchitectures=arm64-v8a -PreactNativeDevServerPort=8081
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb reverse tcp:8081 tcp:8081
```

첫 지도 없는 빌드304작업/10분6초, 지도 포함 빌드326작업/9분16초 성공. 첫 설치와 지도 APK 설치 모두 Success, JDK21 `apksigner verify` 성공. 기본 Java8(x86)로 실행하면 Mac ARM에서 Bad CPU type 오류가 나므로 Java21을 명시한다. 업스트림 deprecated API·D8 stack map 경고는 있었으며 컴파일 실패로 기록하지 않는다. APK는 생성된 `android/app/build/outputs/apk/debug/app-debug.apk`에 있고 Git에는 넣지 않는다.

Metro는 `pnpm exec expo start --dev-client --port 8081`, Android의 Mac 시험 서버 주소는 `http://10.0.2.2:8080`이다. 설치 토큰은 기기 SecureStore에 저장하며 캡처·로그·문서에 출력하지 않는다. ADB UI 입력/캡처·재실행·가상 기기 통신 끊기는 희원이 명시적으로 허용했다.

## 확인 결과

실제 실행 주체는 Codex AI이며 아래 모두 API35 가상 기기에서 UI를 눌러 확인했다. 지도 배경은 실제 NAVER 지도이고 노선 자료·차량/이용 흐름은 DEMO다.

| 시험 | 관찰 결과 |
| --- | --- |
| 정상 지도 | 실제 배경·NAVER 로고·정적 정류장 마커, 마커로 공영차고지 탑승 → 대동1 목적지 선택·확정, 이전 마커 차단·기존 목적지 유지, 오류 시험 후 정상 지도 복구 |
| 실제 HTTP 흐름 | 연결 → 시연 대학 앞 검색 → 후보1 → 시연 시장 → 목적지 저장 → SELECTED |
| 위치 거부 | OS 권한 창에서 거부, 거부 안내 유지 → 위치 없이 탑승 → RIDING/하차 버튼 |
| 로컬 알림 | OS 권한 허용 → 5초 예약 안내 → 홈 이동 → 알림 센터 수신 → 알림 클릭 후 현재 서버 이용 복구 안내 |
| 재실행 복구 | ADB force-stop 후 같은 서버 연결로 기존 이용 복구, 새 이용 생성 없이 하차 가능 |
| 평가 입력 | COMPLETED → 3점·OTHER·android-trial 입력 보관 → force-stop → 동일 입력 복구 |
| 통신 실패 | 가상 기기 Wi-Fi·모바일 데이터 끄기 → 제출 실패·동일 입력/미확인 제출 안내 유지 |
| 재시도 | Wi-Fi·데이터 복구 → 같은 내용 재시도 → 3점 저장 확인·공개 집계 DEMO_DATA 제외 |
| 중복 방지 | 서버 이용 상태 복구 후 이미 평가한 이용 안내, 평가 입력 없음 |
| 큰 글자/작은 화면 | 360dp 폭·font_scale2.0에서 홈/서버 연결·완료 이용 안내/버튼의 줄바꿈과 스크롤 조작 확인, 관찰한 화면에서 겹침·가로 잘림 없음. 전체 상태 조합 검사가 아님 |
| 지도 인증 실패 | 생성된 Manifest만 임시 MIN46_INVALID_KEY로 빌드(42초/14작업), 실제 NaverMap 401 Unauthorized client 로그. 앱 종료 없이 검색 입력 지우기·공영차고지 → 대동1 → 정적 목적지 확인 성공 |

잘못된 ID 시험은 계정의 인증정보를 변경하지 않았다. 생성 Manifest를 원본으로 되돌리고 보관한 정상 APK를 재설치했다. 실제 기기·실차 GPS·원격 FCM/APNs·LTE 전환·배터리/발열·전체 접근성 조합은 미검증이다. Android 알림은 로컬 DEMO 알림이며 실제 하차 알림이 아니다.

화면: [정상 지도](evidence/min73-navermap-android.png), [오프라인 입력 보존](evidence/min73-offline-rating-android.png), [평가 저장](evidence/min73-rating-success-android.png), [2배 글자](evidence/min73-large-text-android.png), [잘못된 지도 ID에서도 수동 확정](evidence/min46-invalid-key-manual-android.png). 캡처 상단이 잘린 부분은 스크롤 위치이며 전체 화면 검증을 대신하지 않는다.

최종 기존 회귀 검사41개·typecheck·웹 export(219모듈/468KB) 통과. 첫 샌드박스 테스트는 tsx IPC EPERM으로 실행되지 않아 권한을 허용한 뒤 같은 명령으로41개를 실행했다. 웹 export나 자동 검사를 실제 OS 시험으로 세지 않는다. React 점검: 플랫폼별 컴포넌트 분리, 안정적인 occurrence 키, 이벤트 기반 선택, 지도 오류 경계, 일회성 타이머 정리, 기존 목적지 검증 재사용, 수동 입력 라벨·버튼 줄바꿈 유지. Secret/실제 ID를 Git diff에 포함하지 않는 별도 검사도 수행한다.
