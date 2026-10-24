# MIN-64 선택 기능 고정 기록 · 2026-10-24

희원/mobile 요청으로 Codex AI가 최신 main `9f4ec32`와 현재 앱·설정을 확인했다. 기본 지도/Android 검증이 미완료인 동안 상단 표시·NFC를 새로 구현하지 않는다. 10/23 새 기능 중단 기준에 따라 이번 발표/QA 빌드에서 아래 기능을 제외한다.

| 기능 | 실제 상태 | 고정 결정 |
| --- | --- | --- |
| iOS Live Activity / Android 지속 상단 표시 | 구현·기기 시험 없음 | 미구현·보류, 진입 버튼·백그라운드 서비스 없음 |
| NFC 탑승 | 계약의 NFC enum만 존재, 앱 읽기/태그 매핑/탑승 구현 없음 | 미구현·제외, 단순 태그 읽기를 탑승 인증으로 쓰지 않음 |
| 원격 푸시 | 민석 10/20 결정으로 이번 두 OS 발표 범위에서 제외 | 로컬 시험 알림만 사용, APNs/FCM 수신 성공을 주장하지 않음 |

확인: mobile/App.tsx·src·app.json 검색에서 NFC/Live Activity 구현이나 진입 경로가 없고, expo-location의 Android foreground service/background location 및 iOS background location은 false다. 생성된 iOS 원격 푸시 entitlement도 로컬 알림 범위에 맞게 제거한다. 기존 수동 탑승·하차·평가와 로컬 알림은 그대로 유지한다. 코드에 없는 선택 기능을 끄는 불필요한 스위치는 만들지 않았다.

현재 기능/의존성 버전과 검증 결과는 같은 PR 및 DEVICE_CHECKS.md에 연결한다. 석환 MIN-68 QA는 이 제외 결정과 무관하게 10/26 시작할 수 있다. 이후 새 선택 기능을 추가하지 않고 기본 흐름 결함을 기존 이슈 범위에서 수정한다. 기능 구현 성공 기록이 아니라 제외/보류 산출물이다.
