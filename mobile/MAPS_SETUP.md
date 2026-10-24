# MIN-46 NAVER 지도 개발 빌드 · 2026-10-24

희원/mobile 요청으로 Codex AI가 구현했다. `@mj-studio/react-native-naver-map` 2.9.1, NMapsMap 3.23.2를 Expo57/RN0.86.3의 로컬 iOS·Android 개발 빌드에서 컴파일했다. 웹은 기존 목록·검색을 제공한다. Expo Go가 아닌 개발 빌드가 필요하다.

## 로컬 설정

NAVER Cloud Maps Application의 두 OS 식별자는 `com.minsdevs.jinjucompanionbus.demo`다. 이 PC의 gitignored `mobile/.env.local`에 `NAVER_MAP_CLIENT_ID`를 설정했다. 다른 PC에서는 계정 담당자가 해당 값을 로컬에 설정한 뒤 prebuild한다. Client Secret은 모바일 앱에서 사용하지 않으며 Git·Linear·문서에 넣지 않는다.

```sh
cd mobile
pnpm install --frozen-lockfile
pnpm exec expo prebuild --platform ios --no-install
# iOS: 생성된 ios/DEMO.xcworkspace에서 본인 Team·연결 기기를 선택해 빌드
# Android: Java21과 ANDROID_HOME 준비 후
pnpm exec expo prebuild --platform android --no-install
cd android
./gradlew :app:assembleDebug -PreactNativeArchitectures=arm64-v8a
```

`app.config.js`가 로컬 ID를 네이티브 설정에만 넣는다. Android 저장소는 app.json의 extraMavenRepos로 등록한다. 지도 플러그인의 iOS 위치 설명 옵션은 사용하지 않고 기존 expo-location의 사용 중 일회성 위치 설명을 유지한다. 로컬 알림에는 APNs entitlement가 필요 없어 `aps-environment`를 제거하며, Personal Team 서명으로 빌드했다. 원격 푸시를 추가할 때는 별도 기존 이슈의 자격·설정 검증이 필요하다.

## 무료량·상한 확인

희원이 직접 결제수단 등록·약관 동의·이용 신청을 했다. 민석의 10/20·24 결정과 희원의 발급 승인을 따라 Codex AI가 `jinju-bus-demo` Application을 Dynamic Map만 선택해 등록했다. 대표 계정과 관찰된 Application 1개, 시험 전 사용량 0을 확인한 뒤 **일 1,000 / 월 10,000 / 초과 허용 안 함**을 저장하고 재확인했다. [콘솔 증거](evidence/min46-quota-1024.png).

[신규 Maps 공식 요금 자료](https://www.ncloud.com/api-cms/service-product/static/maps)는 대표 계정 Dynamic Map 월 600만 건 무료를 안내한다. [대표 계정 FAQ](https://www.ncloud.com/support/faq/prod/2828)도 함께 확인했다. 실제 계정의 대표 여부·다른 Application 사용량·요금 변경을 배포 전에 다시 확인한다. 콘솔에는 한도 반영 지연으로 수 초 초과할 수 있다는 경고가 있다. 실제 한도 도달/요청 차단 부하 시험은 하지 않았으며 절대적인 무과금 보장을 주장하지 않는다. 지금 설정은 무료량보다 낮은 상한과 초과 비허용을 확인한 결과다.

## 선택과 실패 시 동작

홈 정적 노선 지도는 MIN-44 스냅샷의 좌표를 표시한다. 마커·목록 모두 같은 노선/방향/방문 순서 검사를 사용한다. 동일·이전·반대 방향 선택은 유효한 목적지를 덮어쓰지 않는다. 서버 검색과 노선 지도는 서버 ID를 사용하며 정적 fixture ID를 POST하지 않는다. 검색 결과의 나열 순서를 노선 순서로 표시하지 않는다.

지도는 현재 사용자 위치나 실제 차량 위치를 표시하지 않고 위치 권한을 요구하지 않는다. 인증 오류·빈 지도·네이티브 모듈 오류에도 목록·이름 검색을 남긴다. 지도 초기화 이벤트를 인증 성공으로 판정하지 않는다. NAVER 로고는 유지한다. 지도·운행 자료가 DEMO인지 화면에서 구분한다.

실제 iPhone 관찰은 희원, Android 가상 기기 조작은 Codex AI다. [관찰 기록](evidence/min46-device-check-1024.json), [Android 검증](ANDROID_CHECKS.md), [기존 iPhone 흐름](DEVICE_CHECKS.md)을 구분한다. 실제 버스·LIVE/GPS·원격 푸시 성공 근거로 확대하지 않는다.
