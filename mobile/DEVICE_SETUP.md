# iPhone 개발 빌드

iPhone에 개발 빌드를 설치해 앱을 실행하는 방법입니다(MIN-42, 10/11~13).

## 환경

| 항목 | 값 |
| --- | --- |
| 기기 | iPhone 17, iOS 27.0.1, Developer Mode |
| Xcode | 27.0, iOS SDK 27.0 |
| 앱 | 0.0.1, Expo 57.0.27, React Native 0.86.3 |
| 서명 | Xcode Personal Team(무료 개인 계정) |
| 식별자 | `com.minsdevs.jinjucompanionbus.demo` |
| 기타 | CocoaPods 1.17.0 |

## 설치

```bash
cd mobile
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
pnpm install --frozen-lockfile
pnpm exec expo run:ios --device
```

- 처음 설치하면 iPhone 설정 → 일반 → VPN 및 기기 관리에서 개발자 프로파일을 신뢰합니다.
- Personal Team 서명은 7일마다 다시 빌드해 설치합니다.
- 서버 없이 실행하려면 Release 구성으로 JavaScript를 앱에 넣어 빌드합니다.
- 생성된 `ios/`, `android/`는 저장소에 넣지 않고 앱 설정과 lock 파일로 다시 만듭니다.

## 확인한 것

- 10/13: 서명·설치·첫 화면 실행
- 10/14: 손쉬운 사용 최대 글자 크기에서 정류장 선택부터 평가까지 잘림 없이 조작
- 10/24: NAVER 실제 지도와 마커로 목적지 선택
- 10/27: Release 구성 설치, 지도·서버 전체 흐름·평가 저장
- 11/20: 민트 UI 버전 설치와 지도 표시
