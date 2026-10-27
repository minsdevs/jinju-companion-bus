# MIN-67 Mobile QA · 2026-10-27

희원/mobile 요청으로 Codex AI가 실행했다. 시작 main `50f0fe1`, 작업 브랜치 `codex/MIN-67-mobile-qa`. 새 기능·디자인·라이브러리·API 계약은 추가하지 않는다. 10/24의 Android 가상 기기 결과는 [별도 기록](ANDROID_CHECKS.md)이며 오늘 새 실기기 결과로 세지 않는다.

## MIN-68 인계 결함: Windows 웹 시험 서버 403

석환이 10/26 Windows/Edge에서 `pnpm.cmd export:web` → `node scripts/serve-test-web.mjs` → `http://127.0.0.1:8082/`가 403인 문제를 MIN-67에 남겼다. 로컬 임시 수정은 GitHub에 없었다. 기존 코드는 Windows에서도 `root + '/'`로 하위 경로를 판정했다.

같은 경로 판정을 작은 함수로 분리해 Node의 실제 `path.win32`·`path.posix`로 회귀를 작성했다. 수정 전 Windows 홈/중첩 asset 접근 검사만 실패(6개 중1실패), OS별 `sep` 적용 후6개 모두 통과했다. 루트 밖 경로·이름이 비슷한 형제 폴더는 계속 차단한다. 잘못된 퍼센트 인코딩은 서버 예외로 번지지 않고403으로 응답한다. 서버의 localhost/Origin 제한·API forwarding·합성 장애 조건은 유지했다.

`pnpm test`가 기존41개와 경로6개를 함께 실행하도록 연결했다. 이 검사는 Windows 경로 알고리즘을 macOS Node에서 실행한 결과이며 Windows/Edge의 새 직접 실행으로 표시하지 않는다. Platform은 최신 커밋으로 기존 재현 순서를 사용할 수 있고 별도 승인·회신을 병합 조건으로 요구하지 않는다.

## 실제 검사 결과

| 검사 | 실제 결과 / 한계 |
| --- | --- |
| `pnpm test` | 기존41개·경로6개 통과 |
| `pnpm typecheck` | 통과 |
| `pnpm export:web` | 통과,219모듈/468KB |
| 실제 로컬 HTTP | 홈200, encoded traversal403, 잘못된 인코딩403, 이후 홈200으로 서버 유지 |
| 브라우저 UI | 수정한8082 호스트 → DEMO 서버 연결 → 시연 대학 앞 → 후보1 → 시연 시장 → 선택 저장 → 수동 RIDING → COMPLETED → 5점 저장·DEMO_DATA 제외 |
| `verify-server.ts` | 같은8082 호스트를 경유한 실제 HTTP 선택/복구/탑승/하차/평가, 응답 유실 후 같은 내용 재시도, 변경 내용409, 잘못된 입력400·없는 정류장404·토큰 없음401 통과 |
| `verify-ride.ts` | 기존8080 DEMO 서버에서 클라이언트 재생성 후 같은 RIDING, 목적지 변경·이전 목적지400, 오래된 알림 무시, 반복 종료 안정, 취소 평가409, 합성 위치가 차량을 확정하지 않음 통과 |

[브라우저 평가 저장 화면](evidence/min67-web-rating-1027.png)은 웹이며 실제 iPhone 사진이 아니다. HTTP/합성 저장소 검증을 OS 강제 종료·비행기모드·GPS 실제 오차 검증으로 확대하지 않는다. 서버는 기존 `bootTestRun`과 일회용 PostgreSQL이며 원격 운영 서버/DB 변경은 없다. 인증 토큰·원시 좌표는 출력하지 않았다.

재현 명령(서버 실행 후 `mobile/`):

```sh
pnpm test
pnpm typecheck
pnpm export:web
node scripts/serve-test-web.mjs
# 다른 터미널
TEST_API_ORIGIN=http://127.0.0.1:8082 pnpm exec tsx scripts/verify-server.ts
TEST_API_ORIGIN=http://127.0.0.1:8080 pnpm exec tsx scripts/verify-ride.ts
```

Windows에서는 환경변수 설정을 해당 셸 방식으로 하고 `pnpm.cmd`를 사용한다. `verify-ride.ts`의 합성 위치는 시험 자료이며 실제 위치 수집이 아니다.

## 남은 판정

MIN-67 전체는 In Progress다. 최신 iPhone 서명 갱신·설치·실행, 오늘 기기 회귀/증거, 10/28 RC 상태 캡처/문서 일치 검수와 MIN-68의 전체 RC 판정은 이 웹 결함 수정만으로 완료하지 않는다. 실제 Android 휴대폰은 여전히 없으며 에뮬레이터 근거와 구분한다. MIN-58 실제 버스/동의한 참가자 관찰도 별도 미완료다. [발표 인계](MIN74_HANDOFF.md)에 설치·영상 준비 결과를 추가한다.
