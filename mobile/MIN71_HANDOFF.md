# 시연 영상·APK 전달 (MIN-71)

11월 시연 영상과 Android APK를 만들어 팀에 전달한 기록입니다(배희원, 11/13~20).

## 전달 파일 (민트 UI, 앱 소스 `33496ad`)

| 파일 | 내용 |
| --- | --- |
| APK | `jinju-demo-33496ad.apk`, 96,370,028바이트, SHA-256 `89148124…92903422`. JS 내장 Release, ARM64/x86_64 |
| 영상 | `min71-mint-demo.mp4`, 80.2초, 720×1280. 지도 → 정류장 → 버스 비교 → 목적지 → 탑승 → 하차 → 5점 평가 저장 |
| 전달 | Linear MIN-71·68·72 첨부. 10MB 제한에 맞춰 ZIP을 5개로 나누고 다시 합치는 도구(`scripts/reassemble-demo.py`) 포함 |

받은 사람은 같은 폴더에 파일을 모은 뒤 아래 명령으로 복원합니다. 8개 파일 모두 다시 내려받아 해시가 일치하는 것을 확인했습니다(11/17).

```bash
python reassemble-demo.py delivery-manifest.json
python -m zipfile -e jinju-mint-33496ad.zip expanded
```

## 설치

- Android: APK를 설치하고 실행합니다. 에뮬레이터 빌드는 서버 주소 `http://10.0.2.2:8080`을 씁니다.
- iPhone: 11/20 민트 UI 버전을 설치하고 지도·마커 표시를 확인했습니다([DEVICE_SETUP.md](DEVICE_SETUP.md)).
- Windows: 성석환이 11/16 Windows 에뮬레이터에 같은 APK를 설치해 확인했습니다.

## 기여

| 변경 | PR |
| --- | --- |
| 민트 디자인, 탭, 작은 화면·큰 글자 정리 | [#71](https://github.com/minsdevs/jinju-companion-bus/pull/71) |
| 지도 → 정류장·버스 비교 → 목적지 → 탑승 → 하차 → 평가 통합, 개발 설정 숨김 | [#69](https://github.com/minsdevs/jinju-companion-bus/pull/69) |
| Windows 웹 시험 호스트 수정 | [#64](https://github.com/minsdevs/jinju-companion-bus/pull/64) |
| 키보드 완료 동작, 익명 설치 격리 검사 | [#65](https://github.com/minsdevs/jinju-companion-bus/pull/65) |

캡처: [영상 시작](evidence/min71-mint-video-start.jpg) · [마지막 저장 안내](evidence/min71-mint-video-final.jpg)

## 이후 영상

12/4에는 LIVE 데이터와 실제 휴대폰으로 새 시연 영상(`JINJUBUS_SHOWCASE.mp4`, 85초)을 찍었습니다. [USER_DEMO.md](USER_DEMO.md#시연-영상)에 정리했습니다.
