# NAVER 지도 설정

앱 지도는 NAVER Maps(`@mj-studio/react-native-naver-map` 2.9.1, 네이티브 SDK 3.23.2)를 씁니다. Expo 57·React Native 0.86 개발 빌드에서 iOS·Android 모두 컴파일해 확인했습니다(MIN-46, 10/24).

## Client ID

NAVER Cloud Platform의 Maps Application(`jinju-bus-demo`, Dynamic Map)에서 발급한 Client ID를 씁니다. 두 OS의 앱 식별자는 `com.minsdevs.jinjucompanionbus.demo`입니다.

`mobile/.env.local`(Git 제외)에 넣습니다.

```bash
NAVER_MAP_CLIENT_ID=<Client ID>
```

`app.config.js`가 이 값을 네이티브 설정에만 넣습니다. 대표 계정 Dynamic Map은 월 600만 건까지 무료입니다([요금 안내](https://www.ncloud.com/api-cms/service-product/static/maps)).

## 빌드

```bash
cd mobile
pnpm install --frozen-lockfile

# Android (Java 21, ANDROID_HOME 준비)
pnpm exec expo prebuild --platform android --no-install
cd android && ./gradlew :app:assembleDebug -PreactNativeArchitectures=arm64-v8a

# iOS
pnpm exec expo prebuild --platform ios --no-install
# 생성된 ios/ 워크스페이스를 Xcode로 열어 Team과 기기를 고르고 빌드
```

## 지도 동작

- 첫 화면에 진주 중심(35.1802, 128.1076) 지도를 띄우고, 보이는 영역의 정류장을 마커로 표시합니다.
- 지도를 움직여 멈추면 그 중심 반경 1km 정류장으로 갱신합니다.
- 도착 정류장 단계에서는 갈 수 있는 정류장만 표시하고, 마커를 누르면 도착지로 선택됩니다.
- 지도 위 ⌖ 버튼으로 내 위치로 돌아갑니다.
- 웹에서는 지도 자리에 안내 카드를 두고 목록·검색으로 같은 흐름을 씁니다.
