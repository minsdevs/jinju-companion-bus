# MIN-42 iPhone 개발 빌드 준비

희원/mobile · 2026-10-11

MIN-41 앱 커밋 9bf32d6 기반의 MIN-42 작업이다. 아직 실제 설치 성공 기록이 아니다.

## 확인 결과

- iPhone 17 / iOS 27.0.1, USB 연결·paired·Developer Mode Enabled를 devicectl로 확인.
- Xcode 27.0 (27A266a), iOS SDK 27.0, 초기 설정 검사 통과.
- 기본 xcode-select는 CommandLineTools. 아래 명령에서 Xcode 경로를 명시한다.
- 앱 0.0.1, Expo 57.0.27, RN 0.86.3, expo-dev-client 57.0.19.
- 사용자가 Xcode 개인 Apple 계정 추가와 Personal Team 표시를 확인했다. 유료 개발자 프로그램 계정은 없음.
- iOS bundleIdentifier: com.minsdevs.jinjucompanionbus.demo (DEMO 전용).
- iOS 프로젝트 생성(--no-install), typecheck, 테스트 14개 통과.

## 로컬 실행 경로

mobile/README.md의 Node/pnpm PATH를 먼저 설정한다.

```sh
cd mobile
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
pnpm install --frozen-lockfile
pnpm exec expo run:ios --device
```

CocoaPods와 Xcode 개인 계정 서명 준비가 필요하다. 생성된 ios/와 android/는 버전 관리에서 제외한다. 앱 설정과 잠금 파일로 재생성한다. 인증서·계정·기기 식별자는 저장소에 기록하지 않는다.

## 남은 검증

실제 컴파일·서명·설치·아이폰 화면 실행은 아직 미확인이다. 서버 클라이언트와 실제 알림은 연결하지 않았으며 화면의 권한 요청은 Mock이다. 개인 계정 로컬 설치와 원격 푸시 준비는 각각 검증한다. Android 기기 시험은 하지 않았다.

[Apple Personal Team 안내](https://developer.apple.com/help/account/basics/about-your-developer-account): 무료 개인 기기 시험 가능, 프로비저닝은 7일 후 만료되어 재빌드/설치 필요.
[Expo 로컬 개발 빌드](https://docs.expo.dev/develop/development-builds/introduction/)
[Expo 푸시 준비](https://docs.expo.dev/push-notifications/push-notifications-setup/): iOS 푸시 자격 증명에 유료 개발자 계정 필요. 가입·결제는 수행하지 않았다.
