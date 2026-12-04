# 앱·서버 연결

앱이 서버와 통신하는 방식, 토큰 저장, 실패했을 때의 복구를 정리했습니다. 배희원(mobile) 담당으로 MIN-50·51·54·55에서 만들고 검사했습니다.

## 실행

```bash
# 터미널 1: 서버
cd backend && ./gradlew bootTestRun

# 터미널 2: 앱
cd mobile
pnpm install --frozen-lockfile
pnpm contract:generate && pnpm typecheck && pnpm test
EXPO_PUBLIC_API_URL=http://10.0.2.2:8080 pnpm start --dev-client
```

웹으로 확인할 때는 `pnpm export:web` 뒤 `node scripts/serve-test-web.mjs`로 `http://127.0.0.1:8082/`를 엽니다. 이 시험 호스트는 정적 파일과 `/api/v1` 요청을 서버로 넘깁니다.

## 토큰·재시도

- 설치 토큰, 진행 중 `rideId`, 응답을 못 받은 요청은 `expo-secure-store`에 서버 주소별로 저장합니다.
- 응답을 못 받은 요청은 같은 `Idempotency-Key`로 다시 보내므로 탑승·평가가 두 번 생기지 않습니다.
- 서버가 401을 주면 이전 이용과 입력을 지우지 않고 다시 연결하라고 안내합니다.
- URL에는 사용자 정보나 토큰을 넣지 않습니다.

## 입력 보존(MIN-54)

| 순서 | 결과 |
| --- | --- |
| 하차 후 3점·기타·짧은 글 입력 | 저장 안내 |
| 앱 완전 종료 후 다시 열기 | 별점·사유·글 그대로 복구 |
| 비행기 모드에서 제출 | 실패 안내, 입력 유지 |
| 연결 복구 후 다시 보내기 | 서버에 한 번만 저장, 이후 `이미 평가한 이용` 표시 |

## 탑승·목적지·복구(MIN-50)

- 앱을 다시 열면 `GET /rides/active`로 진행 중 이용을 받아 같은 화면으로 돌아갑니다.
- 목적지 변경은 탑승 위치보다 뒤 정류장만 고를 수 있습니다.
- 위치 권한이 없어도 `버스에 탔어요`로 탑승할 수 있습니다.

## 알림(MIN-51)

- 처음 탑승할 때 알림 권한을 한 번 묻습니다.
- 서버의 하차 알림(2·1정거장 전)을 받으면 눌렀을 때 같은 이용 화면으로 들어갑니다.
- 이용이 끝난 뒤 이전 알림을 눌러도 끝난 상태가 유지됩니다.
- Android는 탑승 중 진행 알림과 상단 표시를 함께 띄웁니다([OPTIONAL_FEATURES.md](OPTIONAL_FEATURES.md)).

## 자동 확인 스크립트

실제 서버에 앱의 서버 연결 코드(`src/serverClient.ts`)로 흐름을 돌립니다.

```bash
TEST_API_ORIGIN=http://127.0.0.1:8080 pnpm exec tsx scripts/verify-server.ts
TEST_API_ORIGIN=http://127.0.0.1:8080 pnpm exec tsx scripts/verify-ride.ts
TEST_API_ORIGIN=http://127.0.0.1:8080 pnpm exec tsx scripts/verify-notifications.ts
```

선택·복구·탑승·하차·평가, 응답 유실 후 같은 내용 재전송, 다른 설치의 이용 404, 알림 토큰 등록을 확인합니다. 세 스크립트 모두 통과했습니다(11/15).
