# MIN-55 앱·서버 연결 시험

**2026-10-24 갱신:** 날짜별 기존 결과를 보존한다. [NAVER 지도 개발 빌드](MAPS_SETUP.md)와 [Android 가상 기기 전체 흐름](ANDROID_CHECKS.md)을 추가했다. Mac 시험 서버는 현재 `http://192.168.0.25:8080`, Android 에뮬레이터에서는 `http://10.0.2.2:8080`이다. LAN 주소는 환경마다 바뀌므로 재확인한다. 민석 10/20 범위 결정은 지도 포함 DEMO 통합이고 원격 푸시는 제외다. G1 FAIL_FOR_LIVE·실차 미확인은 유지한다. 최신 MIN-57 지원 여부는 Linear를 확인하고 과거 Todo 기록을 현재 상태로 재사용하지 않는다.

희원/mobile 요청 · 구현/CLI·브라우저 검사: Codex AI · 실기기 화면 확인: 희원.

기준 main `cdcc4a4`, 브랜치 `codex/MIN-55-connected-demo`, 앱 0.0.1 / Expo 57.0.27 / RN 0.86.3. 기존 Spring/계약 v1을 재사용한다. 서버 코드는 수정하지 않았다. 버스 도착 응답은 DEMO이며 실제 지도·GPS·실시간 운행·푸시와 구분한다.

## 실행

이 Mac은 Homebrew OpenJDK 21을 설치하고 기존 Docker Desktop을 실행했다. 전역 Java 설정이나 로그인 파일은 바꾸지 않고 명령별 JAVA_HOME을 사용한다. 다른 PC에서는 설치된 Java 21 경로를 사용한다.

```sh
cd backend
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew bootTestRun
```

임시 PostgreSQL/DEMO 서버가 localhost:8080에 뜬다. 종료하면 시험 DB가 사라지므로 운영 데이터나 영구 서버로 사용하지 않는다. Docker 다운로드는 공식 PostgreSQL 17/Testcontainers 이미지이며 외부 배포·유료 서비스는 만들지 않았다.

다른 터미널에서 mobile/README.md의 Node/pnpm PATH를 설정하고:

```sh
cd mobile
pnpm install --frozen-lockfile
pnpm contract:generate
pnpm typecheck
pnpm test
pnpm export:web
node scripts/serve-test-web.mjs
```

브라우저는 http://127.0.0.1:8082/ → 홈 아래 서버 연결 시험 열기 → 시험 서버 주소도 http://127.0.0.1:8082 로 입력한다. 시험 호스트는 loopback에만 바인딩하고 정적 dist와 /api/v1 요청을 기존 localhost:8080 서버로 전달한다. 다른 Origin/Host와 원격 프록시 대상을 허용하지 않고 토큰·본문을 로깅하지 않는다. Backend CORS나 보안 설정을 변경하지 않았다. Expo 기본 8081 웹에서 다른 origin의 서버를 직접 호출하는 성공은 주장하지 않는다.

아이폰은 보안 저장 네이티브 모듈을 포함한 새 개발 빌드가 필요하다. [기기 빌드 안내](DEVICE_SETUP.md)의 Xcode·CocoaPods 환경을 사용해 `pnpm exec expo run:ios --device --no-bundler`로 설치한다. 기존 캐시 경로의 Hermes tarball을 지정해 동일 버전 다운로드를 재사용했다. `pnpm exec expo start --dev-client --port 8081`로 개발 서버를 시작한다. Mac과 같은 Wi-Fi에서 시험 서버 주소를 **현재 Mac LAN IP:8080**으로 입력한다. localhost는 아이폰 자신이므로 사용하지 않는다. IP가 바뀌면 Expo 개발 클라이언트 URL과 시험 서버 주소를 각각 갱신한다. 공용 환경은 HTTPS가 필요하며 지금의 로컬 HTTP 시험을 외부 배포로 사용하지 않는다.

## 눌러볼 순서

서버 연결 시작 → 서버에서 정류장 검색(시연 대학) → 정류장 ID 구분 → 후보 1 → 탑승 위치 이후 목적지 → 서버에 목적지 선택 저장 → 서버에 탑승 확인 → 서버에서 이용 상태 복구 → 서버에 하차 완료 → 3점/기타/짧은 시험 글 → 평가 제출. 새 이용에서는 잘못 선택 취소도 시험한다. 실제 중간 하차와 취소는 다른 서버 동작이다.

응답의 sourceMode/최신 상태/원천·수신 시각을 표시하고, 불확실 차량에는 공개 점수를 붙이지 않는다. UNKNOWN/STALE 진행에서 남은 정류장을 보류하고 수동 하차는 유지한다. GPS는 이번 연결에 전달하지 않아 UNAVAILABLE이다. DEMO의 CONFIRMED는 서버 시연 상태이며 실차 확인 근거가 아니다.

## 토큰·재시도

Native 설치 토큰·현재 rideId·결과 미확인 요청은 Expo SecureStore에 origin별로 저장한다. 웹 토큰은 메모리에만 보관하며 새로고침하면 새 설치로 연결한다. URL에 사용자정보·query·fragment를 넣지 않고 HTTPS 또는 로컬 시험 HTTP origin만 허용한다. 요청 redirect는 거부하고 토큰은 표시/로그하지 않는다. 401 때문에 자동으로 새 설치를 만들지 않는다.

선택 요청은 서버 전송 전에 본문과 Idempotency-Key를 저장한다. 응답 유실 후 같은 키·본문으로 재시도하고, 서버 active Ride로 같은 선택을 복구하면 남은 선택 키를 정리한다. 평가 계약에는 별도 Idempotency-Key 헤더가 없으므로 **같은 rideId와 같은 본문**을 유지한다. 결과 미확인 평가의 내용을 바꿔 새 평가처럼 재전송하지 않는다. 성공 확인 후 보관한 제출 본문과 화면 입력을 삭제한다. 서버가 이미 평가했다고 확인해도 남은 제출 본문을 정리한다. MIN-54에서 제출 전 별점·사유·기타 입력도 같은 origin/rideId의 초안으로 보관한다. Native는 기존 SecureStore, 웹은 메모리만 사용한다. 입력마다 순서대로 저장하고 성공 뒤 초안을 삭제한다. 앱 강제 종료 직전 아직 저장 중인 입력은 보장하지 않으며, 저장 안내를 확인한 뒤 종료한다. 제출 결과 미확인 요청이 있으면 그 본문을 초안보다 우선 복구하고 입력 변경을 막는다. GPS 추정값은 저장 키나 평가 본문에 사용하지 않는다.

## 실제 검증 결과

- Codex AI: 테스트18개·typecheck·웹 export·계약 타입 재생성 확인. 응답 유실→클라이언트 재생성→같은 선택 키/평가 본문 유지, origin별 토큰 분리, 401 자동 재등록 금지, 복구한 선택 키 정리 검증.
- 실제 기존 Spring + 임시 PostgreSQL에 CLI로 등록201 → 정류장/도착/노선200 → 선택201 → 상태 복구200 → 탑승200 → 하차200 → 평가201을 확인했다. 평가201 응답을 실제 수신 후 의도적으로 버리고 재시도200 → 반복200이 같은 결과를 반환했다. 변경 본문409, 빈 검색400, 없는 정류장404, 인증 없는 조회401 확인. 시험 Ride DB count=1, public_eligible=false를 읽기 전용 SQL로 확인했다. 실제 통신 단절/비행기모드와는 구분한다.
- 320×740 실제 브라우저에서 연결·정류장 선택·이후 목적지·SELECTED/RIDING/복구/COMPLETED·빈 기타/101자 차단·정상 평가 저장을 Codex AI가 조작했다. [서버 평가 저장 캡처](evidence/min55-server-rating-320.jpg). 회색 별점과 불확실 차량 공개 점수 숨김 확인.
- iPhone 개발 빌드 성공(오류0, 경고11), 설치 및 `codesign --verify --deep --strict` 통과. 희원이 같은 Wi-Fi에서 서버 연결 후 정류장 검색 → 후보·목적지 선택 → 탑승 → 하차 → 3점·기타·시험용 글 평가 제출을 직접 실행하고, 2026-10-17 ‘서버 평가 저장 확인’과 ‘공개 집계 제외(DEMO_DATA)’ 표시를 확인했다. 재실행 복구·비행기모드·보안 저장 재검증은 아직 미확인이다.

CLI 재현(임시 bootTestRun에만 명시적으로 실행하며 새 시험 설치/탑승/평가를 생성):

```sh
TEST_API_ORIGIN=http://127.0.0.1:8080 pnpm exec tsx scripts/verify-server.ts
```

## 미완료·인계

실제 NAVER 지도 계정/무료량/키·SDK 호환성은 MIN-46, 실제 GPS/앱 재시작 전체 복구는 MIN-50, 실제 알림/토큰 수신은 MIN-51, 평가 초안의 실제 기기 재시작·비행기모드·Android 검증은 MIN-54/59 범위다. HTTPS 공용 시험 환경·Android·전체 화면/OS 검증 미실행. G1 FAIL_FOR_LIVE 제한은 그대로다. 지도부터 이어지는 최종 통합·실기기 결과가 다 확인되기 전 MIN-55 전체 Done으로 표시하지 않는다. 이 준비만으로 다른 이슈를 완료 처리하지 않는다.

## MIN-54 입력 보존 검증 · 2026-10-19

- 최신 origin/main `9e72426`에서 시작. Codex AI가 테스트26개·typecheck·웹 export·diff 검사를 통과했다. 신규 회귀 검사는 미완성 초안의 클라이언트 재생성, 서버/ride 분리, 느린 저장의 순서 보장과 삭제 후 재생성 방지, 실패한 제출 본문의 우선 복구·성공 후 삭제를 다룬다.
- 실제 로컬 서버를 사용하는 브라우저에서 정류장→후보→목적지→탑승→하차→3점/OTHER 글 작성→제출 없이 접기/다시 열기→서버 상태 복구→같은 글 유지→제출→저장 및 DEMO_DATA 제외를 Codex AI가 확인했다. 브라우저 메모리 검증을 Native SecureStore 재실행 증거로 간주하지 않는다.
- iPhone 기존 앱 실행이 OS 서명/프로파일 검사에서 거부됐다. 기존 Personal Team으로 `xcodebuild -allowProvisioningUpdates -allowProvisioningDeviceRegistration` 빌드와 codesign 검증·재설치는 성공했지만 실행 거부는 계속돼 기기에서 개발자 신뢰 확인 후 재실행에 성공했고 희원이 DEMO 화면·서버 연결을 확인했다. 갱신된 프로파일 유효기간은 10/26까지다. 희원이 미제출 3점·OTHER·시험 글 보관 안내를 확인한 뒤 Codex AI가 앱을 완전히 종료/재실행했다. 같은 서버에 다시 연결해 동일 입력 복구를 희원이 확인했다. 이어 비행기모드와 Wi-Fi 끄기 후 제출 실패 안내·입력 유지도 확인했다. 비행기모드를 끄고 같은 Wi-Fi에서 같은 버튼으로 수동 재시도한 뒤 3점 저장 확인·DEMO_DATA 제외 표시를 희원이 확인했다. 성공 후 서버 상태 복구에서 이미 평가한 이용 안내·입력칸 미표시를 희원이 확인했다. 정적 목적지 PR27 병합(main 0e962ed) 후 통합 테스트26개·typecheck·웹 export도 통과했다. Android·LIVE/G2 실차는 미실행이다.
- 10/19 Codex AI가 실제 임시 서버 CLI 전체 흐름과 평가 응답 유실 후 같은 본문 재시도를 재실행했다. 201→200→200 동일 결과, 변경409/입력400/없는정류장404/인증401. 해당 CLI Ride만 읽기 전용 DB 조회해 평가1건·public_eligible=false를 확인했다. [HTTP 근거](evidence/min54-http.json), [브라우저 저장 결과](evidence/min54-draft-submitted.jpg). 이 DB 결과는 아이폰 비행기모드 결과와 구분한다.

실기기 확인 순서:

1. 같은 Wi-Fi에서 서버 주소를 입력해 연결하고 시험 이용을 하차까지 진행한다. 3점·기타·개인정보 없는 시험 글을 입력하고 저장 안내를 확인한다.
2. 앱을 완전히 종료한 뒤 다시 열고 **같은 서버 주소**로 연결한다. COMPLETED 이용의 별점·사유·기타 글 복구를 확인한다. 새 이용을 만들지 않는다.
3. 비행기모드를 켜고 Wi-Fi도 꺼진 상태에서 제출한다. 실패 안내와 같은 입력이 남고 내용 변경이 잠기는지 확인한다.
4. 비행기모드를 끄고 같은 Wi-Fi에 연결해 수동 재시도한다. 서버 평가 저장/DEMO_DATA 제외를 확인한다. 다시 서버 상태를 복구하면 이미 제출됨으로 표시되고 초안 입력이 없어야 한다.
5. 기기 시험의 DB 1건 확인은 해당 시험 rideId를 서버에서 조회해 별도로 기록한다. 과거 CLI DB 결과를 새 기기 시험 결과로 대신하지 않는다.

10/19 아이폰 시험 문구의 당일 DB 읽기 검사: 서로 다른 시험 Ride 2개가 있었고 각 Ride의 평가 최대/개별 건수는1, 모두3점·DEMO_DATA 공개 제외였다. 전체 문구 검색의2건을 같은 Ride 중복으로 해석하지 않는다. 식별자·설치 토큰·비공개 글은 검증 출력에 포함하지 않았다.


## MIN-50 탑승·목적지·복구 · 2026-10-19

최신 main c2888d2에서 시작했다. 기본 탑승은 위치 없는 수동 확인이다. 차량 미지정 경로는 `candidateVehicleId=null`이며 GPS가 평가 차량·rideId·재시도 본문을 바꾸지 않는다. 같은 노선/방향의 탑승 이후 occurrence로만 목적지를 PATCH하고, 성공 전에는 기존 목적지를 유지한다. 취소는 CANCELLED/평가 없음, 실제 중간 하차는 COMPLETED/평가로 분리한다.

현재/다음/남은 정류장은 서버의 FRESH 진행 응답을 확인했을 때만 표시한다. UNKNOWN/STALE·요청 실패·앱 상태 전환에서는 수치를 숨기고 마지막 기기 수신시각/원천 관측시각을 구분한다. 네트워크 실패 시 메모리의 기존 Ride·목적지·노선은 유지한다. 재실행은 저장된 현재 rideId로 서버를 다시 읽으며 Ride 전체 스냅샷/개인 위치를 영구 저장하지 않는다. 오프라인 재실행에서는 연결 후 복구해야 하며 서버 변경을 성공으로 꾸미지 않는다. 목적지 통과는 안내만 하고 자동 종료하지 않는다.

`restoreActiveFromAlert(rideId)`는 서버 active Ride가 같은 ID이고 SELECTED/RIDING인 경우만 반환한다. 오래된 알림이 현재 이용을 덮어쓰지 않도록 MIN-51에서 호출 후 같은 화면 진입에 사용한다. 알림 수신 자체를 구현/검증한 것은 아니다.

위치는 사용자가 별도 버튼을 눌렀을 때만 사용 중 권한을 요청하고 한 번 측정한다. 거부/실패는 수동 버튼을 남긴다. 좌표·정확도는 사용자가 선택한 서버의 board 요청으로만 전송하고 앱 저장소/화면/로그에 원시 좌표를 남기지 않는다. 측정시각/정확도는 기기 보조 근거로 표시한다. 현재 BoardRideRequest 계약은 시각 필드가 없어 측정시각은 서버에 전송하지 않는다. 백그라운드 수집·상시 추적·NFC·GPS 기반 남은 정류장 계산은 구현하지 않는다. G1 FAIL_FOR_LIVE와 운영 임계값 미확정을 유지한다.

- [Expo SDK57 위치 문서](https://docs.expo.dev/versions/v57.0.0/sdk/location/)를 확인하고 `expo install expo-location`으로 57.0.21을 설치했다. app.json의 foreground 설명과 background 비활성 설정을 prebuild했다. 새 모듈을 쓰려면 네이티브 앱 재빌드가 필요하다.
- Codex AI: 테스트33개·typecheck·웹 export 통과. 위치 거부 시 좌표 읽기 없음, 잘못된 정확도/timeout 거부, origin/ride 분리, board 요청 외 위치 미저장, 목적지 통과 시 상태/대상 불변, 오래된 알림 차단 검사.
- 기존 임시 Spring/PostgreSQL 실제 HTTP: 재생성 클라이언트의 동일 RIDING 복구, 같은 Ride 목적지 변경, 이전 occurrence400, 중간 하차 반복 안정, 평가 공개 제외, 취소 평가409, 합성 GPS의 UNCERTAIN/INCONCLUSIVE 유지. [HTTP 근거](evidence/min50-http.json). 합성 위치는 실제 기기 GPS 검증이 아니다.
- 브라우저 실제 HTTP: 차량 미지정 탑승→UNCERTAIN, 목적지 시장→역 변경→중간 하차→평가 저장/DEMO_DATA 제외, 별도 선택→취소→CANCELLED/평가 입력 없음. [취소 캡처](evidence/min50-cancelled.jpg)·[320px 줄바꿈](evidence/min50-cancelled-320.jpg).
- iPhone: 새 위치 모듈 개발 빌드·설치·codesign·실행 성공(빌드 오류0, 경고1: 기존 Expo 스크립트). 희원이 새 버튼 표시와 위치 권한 거부 후 수동 버튼/거부 안내 유지를 확인했다. 희원이 차량 미지정 수동 탑승 RIDING/시연 시장/UNCERTAIN을 확인했고, Codex AI가 실제 앱 프로세스를 종료·재실행한 뒤 같은 서버에 연결해 동일 탑승/목적지 복구·잘림/겹침 없음을 확인했다. 비행기모드+Wi-Fi 끄기 상태의 복구 실패 안내와 RIDING/시연 시장/서버에 하차 완료 버튼 유지도 희원이 확인했다. 연결 복구 후 목적지 시연 역 변경→중간 하차→COMPLETED/별점 입력까지 희원이 확인했다. Codex AI의 읽기 전용 DB 검사도 해당 시험 설치의 최신 이용 COMPLETED·같은 노선/방향의3번째 목적지를 확인했다.

추가 실기기 확인: 10/19 희원이 iPhone 설정에서 위치를 ‘앱을 사용하는 동안’으로 허용하고 새 선택 이용에서 ‘위치를 한 번 확인해 서버에 보내고 탑승’을 실행했다. RIDING 및 기기 위치 측정 시각·보고 정확도 안내가 보인다고 확인했다. 좌표·정확도 숫자는 요청하거나 기록하지 않았다. 이 결과는 기기 측정과 DEMO 서버 탑승 응답의 화면 확인이며 실제 차량 식별이나 GPS 운영 판정 통과를 뜻하지 않는다. 서버 GPS 근거 enum/저장 상태는 이번 관찰만으로 단정하지 않는다.

미검증: 실제 버스 FRESH 진행·목적지 통과, 실제 차량 GPS 보조 판정, 지도/원격 푸시, Android, 전체 LIVE/G2. MIN-46 지도 자격/SDK·Backend MIN-57/운영 임계값과 별개로 위 독립 흐름을 진행했다. MIN-50 전체 Done 근거로 확대하지 않는다.

## MIN-51 로컬 알림 시험 · 2026-10-19

`expo-notifications` 57.0.23의 로컬 예약·클릭 수신만 연결했다. 원격 기기 토큰 취득이나 APNs/Expo 등록은 호출하지 않는다. Personal Team 로컬 시험에서는 APNs entitlement를 추가하는 notifications config plugin을 적용하지 않았다. 실제 원격 푸시는 계정·자격과 비용 결정이 별도로 필요하다.

명시적으로 연결한 서버 주소와 기존 설치 자격으로만 알림의 이용을 다시 조회한다. 알림 데이터의 URL은 허용하지 않으며, 같은 ID의 서버 RIDING만 연다. 이전/종료 이용은 무시하고 현재 서버 상태를 확인한다. 권한 거부 시 수동 확인·하차를 유지하며 예약 취소와 서버 토큰 DELETE를 시도한다. 로컬 시험은 남은 정류장이나 실제 하차 알림을 검증하지 않는다.

Codex AI의 실제 임시 서버 검사에서 합성 토큰 PUT204 두 번·DELETE204 두 번·빈 토큰400, 동일 RIDING 진입·다른 이용 무시·취소 후 무시를 확인했다. 실제 기기 토큰/원격 전달 증거가 아니다. [HTTP 근거](evidence/min51-http.json).

```sh
# mobile/에서, 명시적으로 선택한 임시 bootTestRun 서버에만 실행
TEST_API_ORIGIN=http://127.0.0.1:8080 pnpm exec tsx scripts/verify-notifications.ts
```

iPhone 17 / iOS 27.0.1에서 개발 빌드·설치·실행은 성공했고 희원이 알림 권한 허용 표시를 확인했다. 첫 시험은 완료/취소된 이용이라 예약 버튼이 비활성화돼 있었다. 새 RIDING 이용에서 예약한 뒤 희원이 실제 알림 수신·클릭 후 동일 RIDING/시연 시장 복구를 확인했다. 이어 별도 시험 알림을 받은 후 이용을 하차 완료하고 이전 알림을 눌렀을 때 COMPLETED 유지도 확인했다. 비활성 버튼 아래에는 필요한 RIDING 상태와 진행 방법을 추가했다. 알림 설정을 끄고 앱에 복귀한 뒤 거부 안내·RIDING·목적지·서버에 하차 완료 버튼 유지도 희원이 확인했다. 실제 원격 푸시는 아직 통과로 기록하지 않는다. MIN-51 전체는 미완료다.

코드는 [PR47](https://github.com/minsdevs/jinju-companion-bus/pull/47)로 main `5e51950139ba674f7a1260357c619de54a6d7f68`에 반영했다. 후속 MIN-59에서 희원이 잠금 화면의 로컬 알림 수신/같은 탑승 복구, 수신한 알림을 남긴 채 앱을 완전히 종료한 뒤 알림 클릭으로 앱 재실행/같은 탑승 복구까지 확인했다. Mac 개발 서버가 연결된 조건이며 원격 푸시나 독립 배포 앱 시험과 구분한다. [MIN-59 실기기 시험표](DEVICE_CHECKS.md)에 실제/미실행·재현 방법·인계를 정리했다.

## MIN-46 지도 설정 사전 점검 · 2026-10-19

Codex AI가 공식 npm의 `@mj-studio/react-native-naver-map@2.9.1`을 임시 폴더에만 내려받고 SHA512를 registry 무결성 값과 대조했다. 프로젝트 의존성/lockfile/app.json/네이티브 파일은 변경하지 않았다. 실제 키 대신 `PRECHECK_NOT_A_KEY`를 사용해 현재 Expo57.0.27의 config-plugins introspection을 실행했다. 지도 SDK/화면을 실행하거나 NAVER 지도 API를 요청하지 않았다. [실행 결과](evidence/min46-sdk-config.json).

- 플러그인의 iOS `NMFNcpKeyId`/기존 `NMFClientId`, Android `NCP_KEY_ID`/기존 `CLIENT_ID` 메타데이터 생성 확인. 이는 인증 성공을 뜻하지 않는다.
- 해당 버전의 `ios.NSLocationWhenInUseUsageDescription` 옵션은 실제로 `NSLocationAlwaysUsageDescription`에 기록됨을 소스와 실행으로 확인했다. 새 권한이 요청됐다는 뜻은 아니다. 이 옵션을 중복 전달하지 않고 기존 `expo-location`의 사용 중 설명을 유지하는 조합을 검사했고, Android 백그라운드 위치 권한이 추가되지 않음을 확인했다. 실제 적용 전 네이티브 생성 결과를 다시 검사한다.
- 공식 문서는 New Architecture RN0.74 이상과 Expo 개발 빌드/CNG를 전제로 한다. 2.9.1의 peerDependencies는 React/RN 모두 `*`, 예제 catalog는 RN0.85.1이다. 우리 앱 RN0.86.3/Expo57의 네이티브 컴파일·실기기 지도 지원을 이 메타데이터만으로 보장하지 않는다. NMapsMap pod 의존성은3.23.2이며 설치/컴파일은 미실행이다.

재현(실제 키 불필요, `mobile/`에서):

```sh
mkdir -p /private/tmp/min46-sdk-preflight
curl -fsSL 'https://registry.npmjs.org/@mj-studio/react-native-naver-map/-/react-native-naver-map-2.9.1.tgz' -o /private/tmp/min46-sdk-preflight/sdk.tgz
tar -xzf /private/tmp/min46-sdk-preflight/sdk.tgz -C /private/tmp/min46-sdk-preflight
node scripts/verify-map-config.cjs
```

스크립트는 config introspection만 실행하고 임시 폴더에서 현재 Expo config-plugins를 재사용한다. SDK 설치 스크립트·기기 빌드·지도 요청은 하지 않는다. 최초 검사는 기존 생성 Info.plist의 사용 중 설명이 이미 있는 것을 확인해 해당 값의 부재를 전제한 검사를 바로잡았고, 기존 설명을 덮어쓰지 않는 조건으로 재검사해 통과했다. 기존 위치 거부/수동 탑승은 재확인됐지만 새 독립 시험으로 중복 집계하지 않는다.

근거: [설치 전제](https://rnnavermap.mjstudio.net/docs), [Expo 설정](https://rnnavermap.mjstudio.net/docs/installation/expo), [2.9.1 소스](https://github.com/mym0404/react-native-naver-map/tree/2.9.1), [플러그인](https://github.com/mym0404/react-native-naver-map/blob/2.9.1/expo-config-plugin/src/index.ts). 실제 Client ID·계정 무료 잔량·상한/초과 차단 조건이 준비되면 희원/mobile이 네이티브 컴파일→키 정상/오류→위치 거부 수동 경로→실기기 지도 표시 순으로 재개한다. 그 전까지 MIN-46은 In Progress다.
