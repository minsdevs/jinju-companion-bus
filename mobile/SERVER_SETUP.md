# MIN-55 앱·서버 연결 시험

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

선택 요청은 서버 전송 전에 본문과 Idempotency-Key를 저장한다. 응답 유실 후 같은 키·본문으로 재시도하고, 서버 active Ride로 같은 선택을 복구하면 남은 선택 키를 정리한다. 평가 계약에는 별도 Idempotency-Key 헤더가 없으므로 **같은 rideId와 같은 본문**을 유지한다. 결과 미확인 평가의 내용을 바꿔 새 평가처럼 재전송하지 않는다. 성공 확인 후 보관한 제출 본문과 화면 입력을 삭제한다. 서버가 이미 평가했다고 확인해도 남은 제출 본문을 정리한다. 제출 전에 타이핑만 한 미제출 초안의 영구 보존은 아직 MIN-54에서 구현해야 하며 이번 저장 성공으로 대체하지 않는다.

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

실제 NAVER 지도 계정/무료량/키·SDK 호환성은 MIN-46, 실제 GPS/앱 재시작 전체 복구는 MIN-50, 실제 알림/토큰 수신은 MIN-51, 미제출 평가 초안·비행기모드·Android 검증은 MIN-54/59 범위다. HTTPS 공용 시험 환경·Android·전체 화면/OS 검증 미실행. G1 FAIL_FOR_LIVE 제한은 그대로다. 지도부터 이어지는 최종 통합·실기기 결과가 다 확인되기 전 MIN-55 전체 Done으로 표시하지 않는다. 이 준비만으로 다른 이슈를 완료 처리하지 않는다.
