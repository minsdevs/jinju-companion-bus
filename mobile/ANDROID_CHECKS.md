# Android 빌드와 전체 흐름 검사

Android에서 앱을 빌드하고 서버와 함께 전체 흐름을 검사한 기록입니다(MIN-73, 10/24 / 이후 12/1~4 갱신).

## 환경

| 항목 | 값 |
| --- | --- |
| 에뮬레이터 | API 35(Android 15) ARM64·x86_64, API 36(Android 16) |
| 화면 | 411dp(1080×2400), 360dp, 글자 배율 2.0 |
| 서버 | `bootTestRun`(DEMO) 또는 LIVE, 주소 `http://10.0.2.2:8080` |
| 실기기 | 12/4 LIVE 시연 영상(실제 휴대폰) |

## 빌드

```bash
cd mobile
pnpm install --frozen-lockfile
pnpm exec expo prebuild --platform android --no-install
cd android
./gradlew :app:assembleDebug -PreactNativeArchitectures=arm64-v8a   # 개발 빌드
./gradlew :app:assembleRelease                                     # JS 내장 빌드
```

## 결과

| 검사 | 결과 |
| --- | --- |
| 지도 | NAVER 배경·로고·정류장 마커, 마커로 정류장·목적지 선택 |
| 전체 흐름 | 정류장 → 도착지 → 버스 → 탑승 → 하차 → 평가 저장 |
| 위치 거부 | 거부 안내 후 `버스에 탔어요`로 계속 진행 |
| 알림 | 권한 허용 → 알림 센터 수신 → 누르면 같은 이용으로 복구 |
| 앱 강제 종료 후 재실행 | 같은 이용 복구, 새 이용 생성 없음 |
| 평가 입력 보존 | 강제 종료 후에도 별점·사유·글 복구 |
| 통신 끊김 | 제출 실패 안내와 입력 유지, 복구 후 재전송하면 한 번만 저장 |
| 중복 방지 | 이미 평가한 이용은 다시 평가하지 않음 |
| 큰 글자·작은 화면 | 360dp·글자 2.0에서 줄바꿈과 스크롤로 모든 화면 조작, 겹침·잘림 없음 |
| 지도 키 오류 | 앱이 종료되지 않고 목록·검색으로 계속 사용 |
| 탑승 중 상단 표시(API 36) | 홈 화면에서도 진행 알림·상단 알약 표시, 1정거장 전·도착 알림 |
| 터치 영역(360dp) | 알림 버튼 48×48dp, 주요 버튼 높이 56dp, 하단 탭 59dp. 모두 48dp 이상 |

캡처: [버스 비교](evidence/android-arrivals.png) · [평가](evidence/android-rating.png) · [완료](evidence/android-done.png) · [글자 2.0](evidence/android-large-arrivals.png) · [360dp](evidence/android-360-arrivals.png) · [상단 표시](evidence/release-ui-live-notification.jpg)
