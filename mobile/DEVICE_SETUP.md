# MIN-42 iPhone 개발 빌드 준비

희원/mobile · 최종 확인 2026-10-13

MIN-41 앱 커밋 9bf32d6에서 시작한 MIN-42 작업이다. iPhone 개발 설치·서명 검증·DEMO 첫 화면 실행을 확인했다. 아래 실패 기록은 해결 과정이며, 실제 알림·서버 연결은 미검증이다.

## 확인 결과

- iPhone 17 / iOS 27.0.1, USB 연결·paired·Developer Mode Enabled를 devicectl로 확인.
- Xcode 27.0 (27A266a), iOS SDK 27.0, 초기 설정 검사 통과.
- 기본 xcode-select는 CommandLineTools. 아래 명령에서 Xcode 경로를 명시한다.
- 앱 0.0.1, Expo 57.0.27, RN 0.86.3, expo-dev-client 57.0.19.
- 사용자가 Xcode 개인 Apple 계정 추가와 Personal Team 표시를 확인했다. 유료 개발자 프로그램 계정은 없음.
- iOS bundleIdentifier: com.minsdevs.jinjucompanionbus.demo (DEMO 전용).
- iOS 프로젝트 생성(--no-install), typecheck, 테스트 14개 통과.
- Homebrew로 CocoaPods 1.17.0 설치 완료.
- 초기 repo1.maven.org 다운로드 지연으로 공식 Maven Central의 repo.maven.apache.org 경로를 명시하여 재시도했다. React Native core release 파일 SHA-1이 배포 헤더와 일치함을 확인했다.

## 로컬 실행 경로

mobile/README.md의 Node/pnpm PATH를 먼저 설정한다.

```sh
cd mobile
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
# 기본 배포 경로가 느린 경우 사용한 Maven Central 경로
export ENTERPRISE_REPOSITORY=https://repo.maven.apache.org/maven2
pnpm install --frozen-lockfile
pnpm exec expo run:ios --device
```

CocoaPods와 Xcode 개인 계정 서명 준비가 필요하다. 생성된 ios/와 android/는 버전 관리에서 제외한다. 앱 설정과 잠금 파일로 재생성한다. 인증서·계정·기기 식별자는 저장소에 기록하지 않는다.

## 남은 검증

컴파일·서명·설치 및 실제 아이폰 DEMO 첫 화면 표시는 아래 2026-10-13 기록에서 확인했다. 서버 클라이언트와 실제 알림은 연결하지 않았으며 화면의 권한 요청은 Mock이다. 개인 계정 로컬 설치와 원격 푸시 준비는 각각 검증한다. Android 기기 시험은 하지 않았다.

[Apple Personal Team 안내](https://developer.apple.com/help/account/basics/about-your-developer-account): 무료 개인 기기 시험 가능, 프로비저닝은 7일 후 만료되어 재빌드/설치 필요.
[Expo 로컬 개발 빌드](https://docs.expo.dev/develop/development-builds/introduction/)
[Expo 푸시 준비](https://docs.expo.dev/push-notifications/push-notifications-setup/): iOS 푸시 자격 증명에 유료 개발자 계정 필요. 가입·결제는 수행하지 않았다.

## 2026-10-11 빌드 시도 결과

CocoaPods 의존성 설치 완료. Hermes 중복 다운로드 지연을 피하기 위해 React Native가 지원하는 `HERMES_ENGINE_TARBALL_PATH`에 이미 다운로드·검증한 동일 버전 debug tarball을 지정했다. 이 설정은 해당 Mac의 일회성 빌드 환경에만 적용하며 계정·서명 정보와 함께 커밋하지 않는다.

연결된 iPhone을 선택한 후 Expo CLI가 `No code signing certificates are available to use.`로 종료했다. 계정 추가만으로 개발 인증서가 자동 생성되지 않은 상태다. Xcode → Settings → Apple Accounts → Personal Team → Manage Certificates → + → Apple Development 생성 후 위 기기 실행 명령을 다시 실행한다.

앱 컴파일·설치·화면 실행은 미실행으로 유지한다. 기기 식별자와 개인 인증서 내용은 기록하지 않았다.

## 인증서 신뢰 문제 해결

사용자가 Apple Development 인증서를 생성한 뒤에도 유효한 identity가 0개였다. 진단 결과 개발 인증서의 발급자는 Apple WWDR G3였지만 키체인에는 2023년에 만료된 이전 WWDR 인증서만 있었다. Apple PKI의 공식 AppleWWDRCAG3.cer를 내려받아 검증하고 로그인 키체인에 추가한 뒤 유효한 identity 1개를 확인했다. 신뢰 강제 허용이나 기존 인증서 삭제는 하지 않았다.

[Apple WWDR 안내](https://developer.apple.com/help/account/certificates/wwdr-intermediate-certificates)
[Apple PKI](https://www.apple.com/certificateauthority/)

기기 빌드 재시도에서 앱 컴파일·링크와 프레임워크 포함 단계까지 진행했다. 이후 codesign 프로세스가 실행 중이며 키체인 승인 여부를 사용자에게 확인 요청했다. 빌드 완료·설치 성공은 아직 확인하지 않았다.

## 2026-10-11 설치 확인

키체인 접근 승인 후 빌드 성공(오류 0, Expo Dev Launcher 스크립트 의존성 경고 1). 첫 설치는 React.framework 서명 누락 오류(0xe800801c)로 실패했다. `pnpm exec expo run:ios --device --no-build-cache --no-bundler`로 생성 캐시를 지우고 재빌드한 뒤 설치됐다. `codesign --verify --deep --strict` 통과, devicectl 앱 목록에서 bundleIdentifier와 앱 0.0.1/빌드 1 확인.

실행 요청은 기기 보안 정책으로 거부됐다. 사용자에게 아이폰 설정 → 일반 → VPN 및 기기 관리 → 개발자 앱에서 본인 개발자 프로필 신뢰를 요청했다. 설치 성공과 실제 DEMO 화면 실행을 구분하며 화면 실행은 아직 미확인이다. Expo 개발 서버는 `pnpm exec expo start --dev-client --port 8081`로 시작한다.

사용자가 개발자 프로필 신뢰 완료를 알린 후 devicectl launch가 성공 응답을 반환했다. 개발 클라이언트에 로컬 Metro URL도 전달했다. 앱 프로세스 실행 성공과 DEMO 화면 표시 성공은 구분하며, 실제 화면은 사용자 확인 대기 중이다.

## 2026-10-12 흰 화면 수정 및 재검증

사용자가 실제 기기에서 흰 화면을 확인했다. 로컬 iOS JavaScript 번들 생성은 HTTP 200으로 성공했지만, 이를 기기 화면 실행 성공으로 간주하지 않는다.

[Expo 공식 iOS Scene 안내](https://github.com/expo/fyi/blob/main/ios-scene-lifecycle.md)에 따르면 Xcode 27 / iOS 27에서는 Scene lifecycle이 필요하고 SDK 57은 기본적으로 이전 lifecycle을 사용한다. 기존 생성 코드에 Scene manifest가 없는 것을 확인하여, SDK 57 호환 `expo-build-properties` 57.0.22와 `ios.enableSceneSupport: true`를 추가했다. Expo 57.0.27은 안내의 최소 패치 57.0.23 이상 조건을 충족한다.

prebuild 후 생성된 AppDelegate의 `ExpoReactNativeFactoryProvider` 적용과 Info.plist의 `EXExpoAppSceneDelegate` 선언을 확인했다. 기존 테스트 14개 및 typecheck 통과. 수정본 기기 빌드·설치·실제 화면 확인은 아직 진행 중이다.

## 2026-10-13 수정본 설치

React Native core release 재다운로드 후 SHA-1 `4deb283f1b51d5f7dff121d353dadd93c97c43a2`가 공식 배포 헤더와 일치했다. CocoaPods의 Hermes 별도 다운로드가 실패하여, 이미 보관한 동일 버전 파일을 `HERMES_ENGINE_TARBALL_PATH`로 지정해 재시도했다.

Scene 설정 수정본(834605d)이 Xcode 빌드 성공(오류 0, 기존 Expo Dev Launcher 스크립트 경고 1), iPhone 재설치 완료, `codesign --verify --deep --strict` 통과했다. devicectl로 개발 클라이언트 URL을 전달한 앱 실행 요청도 성공했다. 실제 DEMO 첫 화면 표시는 사용자 확인 대기 중이며 서버 연결·시험 알림 수신은 여전히 미검증이다.

이후 사용자가 “DEMO 첫 화면이 보여요”라고 실제 화면 표시를 확인했다. Mac의 LAN 주소 변경도 확인하여 개발 클라이언트를 현재 주소로 다시 열었다. 설치·첫 화면 실행은 확인 완료이며 전체 화면 흐름 회귀 시험이나 실제 알림 수신 성공을 의미하지 않는다.

MIN-51·55·59 인계: 로컬 실행은 위 명령을 사용하고, Mac과 iPhone을 같은 네트워크에 연결한다. 무료 Personal Team으로 개발 설치가 가능하나 7일 프로비저닝 만료 시 다시 빌드·설치한다. 원격 iOS 푸시는 유료 개발자 계정/푸시 자격 증명 및 MIN-47 서버 계약 준비가 필요하다. 현재 계정은 무료이고 실제 알림·토큰 등록·서버 연결은 미실행이다. Android 시험 기기는 확인되지 않았으며 Firebase/FCM 설정 및 Android 실제 수신 시험도 미실행이다. 이 제약은 로컬 화면·권한 거부·오래된 알림 처리 등 독립 구현과 구분한다.

최신 main 병합 시 README의 실행 안내와 기존 재현 순서를 모두 보존했다. 병합 후 main의 기존 테스트 13개 및 typecheck를 다시 실행해 통과했다(이전 14개 기록은 당시 브랜치 기준). 네이티브 빌드 설정은 동일하며 실제 기기에서 확인한 범위는 첫 화면 표시다.
