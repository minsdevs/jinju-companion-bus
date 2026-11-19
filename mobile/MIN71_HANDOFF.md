# Mobile 시연·설명·전달 · MIN-71

## 현재 전달본 · 민트 디자인 (11/14 녹화·업로드, 11/17 재다운로드 검증)

희원/mobile 요청으로 Codex AI가 앱 소스 `33496ad`(민트 PR71/main `2c80d5c`)의 실제 지도를 포함해 지도→정류장→두 버스 비교→목적지→탑승→하차→5점 평가 저장·공개 집계 제외를 녹화했다. 새 화면의 최종 시연 파일은 아래 민트 파일이다. 이전 파일은 역사로 보존한다.

| 산출물 | 실제 파일·검증 |
| --- | --- |
| APK | `jinju-demo-33496ad.apk`, 96,370,028바이트. SHA256 `89148124f085062612a87c5fd10e01db934b5049600f99927745503292903422`. 기존 debug 서명/JS 내장 Release, ARM64/x86_64 포함. [빌드 manifest](evidence/min76-mint-build.json) |
| 영상 | `min71-mint-demo.mp4`, 80.1971초·720×1280·1,027프레임 전부 디코딩 성공. 6,847,261바이트, SHA256 `95db36051d09d0b628956fa0583a68ac3f7114ae6d5d063e55aa2bfaa3a7310b`. 시작 실제 지도/DEMO와 마지막 저장·공개 제외까지 정확한 시각 프레임 검수. 무음 가상 기기 영상이며 iPhone 촬영이 아님. [영상 manifest](evidence/min71-mint-media.json) |
| 다운로드 | APK는 MIN-71·MIN-68 Resources의 **‘민트 ·’ 파일 7개**, 영상은 MIN-71·MIN-72의 **‘민트 DEMO 시연 · 80.20초’**. 8/8 재다운로드 해시 일치·분할 ZIP 복원·CRC·내부 APK 해시 통과. [전달 manifest](evidence/min71-mint-delivery.json), [검증](evidence/min71-mint-verification.json) |

무료 10MB/파일 한도로 ZIP을5개 파트로 나눴다. `jinju-mint-33496ad.zip.part001`~`part005`와 **민트** `delivery-manifest.json`, `reassemble-demo.py`를 같은 빈 폴더에 받는다. 변경 전 소스08180e5의 manifest/파트와 섞지 않는다.

```sh
python reassemble-demo.py delivery-manifest.json
python -m zipfile -e jinju-mint-33496ad.zip expanded
```

ZIP은 APK·INSTALL.md·공개 빌드 manifest만 포함하며 Secret/토큰을 넣지 않았다. ZIP36,628,067바이트, SHA256 `2f2d4017ea7f47c3a0bf82171dbf3d6ed652679dbba710e250b662677e311bdc`. 로컬 파일은 `mobile/android/app/build/outputs/demo/min76-mint-33496ad.apk`, `mobile/android/app/build/outputs/demo/min71-mint-demo.mp4`다. 실행 주소 `10.0.2.2:8080`은 에뮬레이터 호스트용이고 Metro는 필요 없다.

11/16 석환/platform 요청으로 Codex AI가 같은 APK·영상 다운로드/검수 및 Windows API35 x86_64 변경분 설치를 기록했다(MIN-71 댓글·MIN-72 설명). 이는 **Platform 실행 근거**이며 희원/Codex의 Mac ARM64 전체 흐름을 Windows 재실행으로 표현하지 않는다. MIN-68은 내부 DEMO 기준 Done이다. 새 빌드나 검사 전체 재실행 없이 최신 main `1e23c02`의 Backend 문서 변경만 반영했다.

11/20 선택 항목이던 새 iPhone 설치를 희원 요청으로 완료했다. 민트 화면·실제 지도/마커는 희원이 직접 확인했으며 새 전체 탑승/평가 검사는 미실행이다. [iPhone 기록](evidence/min71-iphone-mint-1120.json). 최종 발표 PDF/PPT는 희원의 최근 답변 ‘아직없음’과 MIN-72 11/16 기록에서 미준비여서 자료 대조만 계속 미실행이다. MIN-71은 이 항목 때문에 In Progress를 유지한다. MIN-33은 안내 부모 이슈로 같은 잔여 항목을 따른다. 새 필수 Mobile 배정은11/17 재조회에서 없었다. 소급 완료·다른 팀원 승인 대기를 조건으로 추가하지 않는다.

### 알려진 안내 문제와 시연 우회

MIN-58의 Platform 실제 관찰은 미해결로 보존한다. 새 기능/일반 개선을 중단한 MIN-75 기준에 따라 이번 전달 작업에서 P2를 고쳤다고 쓰지 않는다.

- 정류장 조회 실패는 **검색**으로 재조회한다. ‘선택 결과 다시 확인’은 결과 미확인 이용 선택을 위한 버튼이며 정류장 검색 복구용으로 쓰지 않는다.
- 평가 입력 오류 또는 위치 거부 때 연결 장애 문구가 함께 보일 수 있다. 유효 점수/사유를 입력하거나 **위치 없이 탑승했어요**로 진행한다. 실제 통신 장애 여부와 구분한다.
- 오프라인 재시도 후 저장은 됐는데 연결 실패 안내가 남으면 **이용 상태 다시 확인**을 누른다. 이미 평가한 이용에는 새 평가를 만들지 않는다.
- Windows 헤더 종 모양 아이콘의 일부 터치 관찰은 원인 미확정이다. **하단 내 이동 탭**이 정상 우회 경로다. 원인 확정/수정 완료로 표현하지 않는다.

[영상 시작](evidence/min71-mint-video-start.jpg) · [마지막 저장 안내](evidence/min71-mint-video-final.jpg) · [사용자 UI](MINT_UI.md).

---

## 이전 전달 이력 · 소스08180e5 / 11/13~14

희원/mobile 요청, Codex AI 실행. 최신 기준은 MIN-75의 재생/DEMO 시연이다. 실차·실사용자 관찰·LIVE·원격 푸시를 완료로 표현하지 않는다. 기기 조작과 자동 검사 실행 주체는 아래처럼 구분한다.

## 담당과 기여

희원은 mobile을 담당한다. 희원 요청으로 Codex AI가 앱 화면·서버 연결·입력 보존·오류 복구 및 아래 자동 검사를 실행했다. 기존 iPhone 최대 글자·지도·평가·로컬 알림 관찰은 희원이 직접 확인했다. 이번 사용자용 화면·Release 후보의 신규 실행은 Android 에뮬레이터에서 Codex AI가 수행하며 iPhone 신규 설치 결과로 확대하지 않는다.

| 변경 | 근거 |
| --- | --- |
| 민트 디자인·탭·작은 화면/큰 글자 정리 | [PR71](https://github.com/minsdevs/jinju-companion-bus/pull/71), [민트 검사](MINT_UI.md) |
| 사용자용 지도→정류장·버스 비교→목적지→탑승→하차→평가 통합, 개발 설정 숨김, 한국어 표시 | [PR69](https://github.com/minsdevs/jinju-companion-bus/pull/69), [실행·검증·대본](USER_DEMO.md) |
| Windows 웹 시험 호스트의 정상 경로 403 수정, 탈출 경로 차단 유지 | [PR64](https://github.com/minsdevs/jinju-companion-bus/pull/64), [QA](QA_CHECKS.md) |
| 주소/기타 입력의 키보드 완료 동작·입력 보존, 익명 설치 격리 검증 | [PR65](https://github.com/minsdevs/jinju-companion-bus/pull/65), [QA](QA_CHECKS.md) |

### 발표 설명 초안

> 저는 mobile 파트에서 지도에서 정류장과 버스를 고른 뒤 목적지 선택, 탑승, 하차, 평가까지 이어지는 화면을 정리했습니다. 위치나 알림을 허용하지 않아도 수동으로 이용할 수 있고, 통신 실패 때는 평가 입력을 보존해 같은 내용으로 다시 제출할 수 있습니다.
>
> 시연은 실제 지도 배경과 DEMO 운행 데이터로 진행합니다. 실차 검증과 서버 원격 푸시를 완료한 것은 아닙니다. 서버 상태·차량 확인·공개 평가 자격은 서버 응답에 따르며 위치가 가깝다는 이유만으로 차량을 확정하지 않습니다.

이 문구는 희원이 사용할 수 있는 설명 초안이다. 실제 낭독·발표를 확인한 기록이 아니다.

## 설치와 사용

실제 버튼과 실패 복구를 포함한 9단계 대본은 [USER_DEMO](USER_DEMO.md)를 따른다. 서버는 같은 머신의 Java21·Docker 환경에서 기존 `backend/gradlew bootTestRun`을 실행한다. 서버·fixture 버전과 임시 DB 재시작 시 주의는 [Backend manifest §8](../backend/docs/RC_MANIFEST.md#8-데모-시연-서버-고정-2026-11-04)을 따른다.

앱은 `com.minsdevs.jinjucompanionbus.demo`, 0.0.1(1). Android 가상 기기 연결 주소는 빌드 때 넣은 `http://10.0.2.2:8080`이다. 이 주소는 **에뮬레이터가 실행되는 컴퓨터**의 서버를 가리킨다. 다른 사람 Mac의 서버를 자동으로 가리키지 않는다. 물리 휴대폰용 서버 주소가 아니다. 기본 사용자 화면에 주소 입력란은 없다.

Release 후보에는 JS가 들어가며 Metro와 구분한다. 실제 빌드·서명·설치 및 전체 흐름을 확인한 파일만 아래 인계 기록에 최종 파일로 적는다. Release는 기존 debug 키로 서명하는 내부 시연용이며 스토어 배포/운영 인증이 아니다. SDK 공개 식별자가 앱 안에 포함되는 일반 네이티브 설정과 Secret·개인 토큰을 구분하며 Secret은 넣지 않는다.

`EXPO_PUBLIC_API_URL`로 HTTP 에뮬레이터 주소를 설정했을 때만 Android의 `10.0.2.2` 예외를 적용한다. 나머지 주소의 cleartext 보호는 유지한다. 다른 네트워크/기기 주소가 필요하면 HTTPS 주소로 별도 빌드를 준비한다. 서버 재시작으로 기존 토큰이 401이면 자동 새 설치/이용을 만들지 않는다. 담당자는 새 로컬 포트·빌드 설정으로 새 시연 연결을 준비하고 기존 입력을 임의로 지우지 않는다.

## 자료 대조·한계

| 자료에서 표현할 내용 | 확인 근거/표현 제한 |
| --- | --- |
| 실제 지도 | Android 가상 기기 NAVER 지도·로고·정류장 마커. 정류장·버스는 시연 데이터 |
| 탑승/평가 | 실제 로컬 DEMO HTTP 응답. 시연 평가는 공개 집계에서 제외 |
| 위치 | OS 거부와 수동 탑승 대안. 실차 GPS 정확도·자동 차량 인증 성공 아님 |
| 알림 | 휴대폰 로컬 시연 알림. 서버 하차 원격 푸시 성공 아님 |
| 큰 글자 | Android 360dp·font_scale=2.0에서 확인한 지도/평가 결과·줄바꿈. 모든 기기 조합 통과 아님 |
| 사용자 관찰 | 이번 새 사용자·실차 관찰은 미실행. AI 조작을 참가자 관찰로 집계하지 않음 |
| iPhone | 기존 결과는 보존. 이번 새 UI 설치·서명 갱신 미실행(기존 11/03 만료 기록) |

11/13 희원이 최종 발표자료가 ‘아직 없음’이라고 직접 답했다. 바탕화면·다운로드의 관련 PDF/PPT도 확인되지 않았다. 위 표는 검증 결과에 근거한 발표 자료 대조 기준이며, 아직 받지 않은 최종 슬라이드/PDF를 열어 대조했다고 기록하지 않는다. 전체 팀 최종본 판정·자료 취합은 MIN-68·MIN-72 담당 범위다.

## 이전 파일·다운로드 검증

소스 `08180e5`, PR69 main 병합 `f2abc20`. 빌드 정보는 [manifest](evidence/min76-build.json), 파일 복원 정보는 [delivery manifest](evidence/min71-delivery.json), 영상 검사는 [media](evidence/min71-media.json)다.

- APK: 96,362,976바이트, SHA-256 `9df09f249712b6f67dd1d8281bd1db5344f63ffa1b7ef3880396ccd82b434c45`. JS 내장 Release·v2 서명·ARM64/x86_64. 새 API35 ARM64 기기에서 Metro 없이 지도부터 5점 평가 저장·공개 제외까지 확인했다. x86_64 코드는 포함했지만 Windows 직접 실행은 미검증이다.
- 영상: 83.7468초, 720×1280, 1,274프레임 전체 디코딩 성공. 마지막 저장 안내의 정확한 시각 장면까지 검수했다. 9,623,979바이트, SHA-256 `b87559d8a242abb4b7fec76e21f6e86606db1d100b0cb588e265eb4ec38e61f9`. 새 무음 가상 기기 녹화이며 예전 iPhone 영상을 재사용하지 않았다. MIN-71·MIN-72 Resources에서 한 파일로 받는다. 재다운로드 크기·해시 일치.
- APK ZIP: 36,623,789바이트, SHA-256 `a89b2196057592983d1c2c089310cac6b7738bdbea7514284c8f2605227ebf5f`. APK·독립 INSTALL.md·빌드 manifest 포함. Linear 무료 파일당10MB 제한 때문에 5개 파트로 나눴다. MIN-71·MIN-68 Resources에서 `part001`~`part005`·`delivery-manifest.json`·`reassemble-demo.py`를 같은 빈 폴더에 받는다. 유료 플랜은 사용하지 않았다.

```sh
# Windows는 python 또는 py -3 사용
python reassemble-demo.py delivery-manifest.json
python -m zipfile -e jinju-demo-08180e5.zip expanded
```

Git 저장소의 `mobile/scripts/reassemble-demo.py`도 같은 도구다. 파트별 크기/해시와 최종 ZIP 해시를 확인하며 다른 기존 출력 파일을 덮어쓰지 않는다. Linear에서 실제 7개 파일을 다시 내려받아 7/7 원본 해시 일치, ZIP 복원·내부 APK 해시 일치를 확인했다. 복사본의 첫 파트 1바이트 변조 시 출력 생성 전에 거부한 음성 검사도 통과했다. 원본 파일은 보존했다.

확인 후 사용한 APK/영상은 로컬 generated build 출력에도 보관하며 Git에 큰 바이너리를 올리지 않는다. 설치·시연 문서와 캡처·해시는 저장소와 Linear에서 연결한다. 전체 팀 최종본 판정은 MIN-68 담당 범위다.

## 실제 남은 항목

최종 발표 PDF/PPT가 아직 없어서 화면·설명과 최종 발표자료의 일치 대조는 **미실행**이다. 희원/Codex는 파일 경로 또는 Linear 자료 링크를 확보하면 위 대조표와 실제 영상으로 검수한다. 최종 공통 자료 준비는 민석/MIN-72에 연결한다. 승인·회신 자체를 완료 조건으로 추가하지 않는다. MIN-71은 이 자료 대조가 끝나기 전 전체 Done으로 처리하지 않는다. 이전 10/27 iPhone 영상(61.41초)은 옛 UI 백업이며 이번 사용자 화면 최종 영상으로 재사용하지 않는다.
