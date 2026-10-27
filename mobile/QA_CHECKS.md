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

MIN-67 전체는 In Progress다. 아래 추가 기록에서 iPhone Release 서명 갱신·설치·실행 및 확인한 흐름을 구분한다. 10/28 RC 상태 캡처/문서 일치 검수, 남은 두 OS 기기 회귀와 MIN-68의 전체 RC 판정은 이 부분 결과만으로 완료하지 않는다. 실제 Android 휴대폰은 여전히 없으며 에뮬레이터 근거와 구분한다. MIN-58 실제 버스/동의한 참가자 관찰도 별도 미완료다. [발표 인계](MIN74_HANDOFF.md)에 설치·영상 준비 결과를 연결한다.

## 10/27 추가 실제 HTTP·iPhone 설치

`verify-ride.ts`에 독립 저장소를 쓰는 두 번째 익명 설치 검사를 추가했다. 서로 다른 토큰임을 내부에서 대조하고 토큰은 출력하지 않는다. 다른 설치의 이용 조회·탑승·하차·목적지 변경은 모두404, 다른 설치의 활성 이용은 null임을 실제 DEMO API에서 확인했다. 기존 이용의 정상 탑승·변경·종료는 계속 통과했다. [인증값 없는 결과](evidence/min67-installation-isolation-1027.json). 이는 실제 iOS 삭제/재설치의 Keychain 수명 검증과 구분한다. 추가 후 해당 통합 명령과 typecheck 통과.

iPhone17/iOS27.0.1의 기존 무료 프로파일이 만료돼 자동 서명 갱신을 실행했다. 원본 프로젝트의 Xcode 빌드는 `NSFileCoordinator`의 프로젝트 읽기에서 대기해 해당 프로세스를 중단했다. 원본을 지우거나 설정을 바꾸지 않고 `/private/tmp/min67-native`에 생성된 iOS 프로젝트와 앱 소스를 복사하고 기존 node_modules를 연결했다. 복사 완료 전 첫 임시 빌드는 Hermes 경로 없음으로 실패했고, 복사/연결 완료 후 Debug 빌드는 성공했다. 근본 파일 조정 서비스 문제를 해결했다고 주장하지 않는다.

Debug 서명·설치는 성공했고 새 프로파일 신뢰를 희원이 직접 허용한 뒤 OS 실행 요청도 성공했다. 하지만 개발 화면이 보이지 않았고 Metro 번들 수신 기록이 없어 Debug 시연 실행을 성공으로 판정하지 않았다. Safari의 status 파일 다운로드 보고는 네트워크 도달 추정이며 앱 로컬 네트워크 권한 검증이 아니다. 진단 콘솔/디버거로 결정적 원인을 찾지 못했다.

같은 소스의 기존 Release 구성으로 JavaScript 내장 빌드·codesign·설치·실행을 완료했고 희원이 실제 DEMO 홈을 확인했다. 앱0.0.1(1), 동일 번들 ID, 개발 서명이며 스토어 배포가 아니다. 새 프로파일은 **11/3 23:05:07 KST** 만료다. 앱 시작에는 Metro가 필요 없지만 서버 시험은 Mac DEMO 서버·같은 Wi-Fi가 필요하다. 실제 지도/API·영상 결과는 [10/27 빌드 기록](evidence/min74-build-1027.json)과 [발표 인계](MIN74_HANDOFF.md)에 별도로 기록한다. Debug 문제를 코드 수정으로 해결한 것으로 표시하지 않는다.

희원이 Release 앱의 실제 지도/마커 → 새 Mac 주소로 연결 → 정류장/후보/목적지 → 수동 탑승/하차 → 3점·기타 평가 저장/DEMO_DATA 제외를 확인하고 화면 기록을 사진 앱에 저장했다고 답했다. 영상의 Mac 전송·파일 재생 검증은 아직 없다.

## 사용자 관찰 후 키보드 닫기 보정

희원이 서버 주소·기타 글 입력 뒤 키보드를 닫기 어렵다고 요청했고, 실제 iPhone의 체크/완료 키 동작을 확인한 뒤 별도 화면 버튼은 필요 없다고 결정했다. 최종본은 별도 닫기 버튼 없이 주소/서버 기타/기존 Mock 기타에 `returnKeyType="done"`, `submitBehavior="blurAndSubmit"`, `onSubmitEditing={Keyboard.dismiss}`를 적용한다. 현재 RN Web0.21의 Enter 처리에도 같은 동작을 주도록 `blurOnSubmit`을 함께 설정했다(네이티브에서는 submitBehavior가 우선). 값·탑승·평가 상태는 변경하지 않고 서버 연결/평가 제출도 자동 실행하지 않는다. 기타의 줄바꿈 금지 계약과 긴 글의 multiline 표시는 유지한다. iOS ScrollView는 `automaticallyAdjustKeyboardInsets`로 키보드 크기에 맞춰 스크롤 여백을 조정한다.

근거: [RN TextInput](https://reactnative.dev/docs/textinput), [ScrollView](https://reactnative.dev/docs/scrollview), 설치된 RN Web TextInput의 blurOnSubmit 분기. 새 의존성/디자인 체계는 없다. React 점검: 불필요한 키보드 상태/이벤트 구독·복제된 입력 상태 없이 기존 제어 입력·접근성 라벨·저장 핸들러를 유지했다.

변경 후 기존41개+경로6개·typecheck·웹 export 통과. 실제 iPhone 완료 키 동작은 희원이 확인했고, 버튼 제거 뒤 typecheck·웹 export 및 Release 재빌드·codesign·기기 재설치/실행을 통과했다. 최종 브라우저에서 주소와 기타의 Enter 후 값 유지·포커스 해제·자동 제출 없음이 확인됐다. [최종 웹 보존 화면](evidence/min67-keyboard-other-web-1027.png)은 실제 OS 키보드 증거가 아니다. 기존 녹화는 이 작은 보정 전 빌드임을 [빌드 기록](evidence/min74-build-1027.json)에 구분했다.
