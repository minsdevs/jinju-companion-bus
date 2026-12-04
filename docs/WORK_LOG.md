# 작업 기록

진주동행버스 팀(4I조)이 Linear에서 관리한 작업 가운데 완료한 49개를 옮긴 목록입니다. 작업 하나마다 브랜치와 PR 하나로 코드를 반영했습니다.

| 이름 | 파트 | 완료한 작업 | 병합한 PR(12/4 기준) |
| --- | --- | ---: | ---: |
| 채민석 | 서버·프로젝트 관리 | 18 | 28 |
| 배희원 | 모바일 앱 | 15 | 26 |
| 김현준 | 버스 데이터·실시간 연동 | 15 | 22 |
| 성석환 | 통합 검사·배포 | 1 | 1 |

- 병합된 PR 전체: [Pull requests](https://github.com/minsdevs/jinju-companion-bus/pulls?q=is%3Apr+is%3Amerged)
- 커밋 기록: [main](https://github.com/minsdevs/jinju-companion-bus/commits/main)
- 최종 시연 빌드 변경: [live-demo-changes.md](live-demo-changes.md)

## 완료한 작업

| 이슈 | 파트 | 담당 | 작업 | 계획 기간 | 완료일 | PR |
| --- | --- | --- | --- | --- | --- | --- |
| MIN-35 | 공통 | 채민석 | 계정·저장소 연결 확인 | 10/04~06 | 10/16 | [#1](https://github.com/minsdevs/jinju-companion-bus/pull/1), [#2](https://github.com/minsdevs/jinju-companion-bus/pull/2), [#3](https://github.com/minsdevs/jinju-companion-bus/pull/3), [#4](https://github.com/minsdevs/jinju-companion-bus/pull/4), [#13](https://github.com/minsdevs/jinju-companion-bus/pull/13), [#14](https://github.com/minsdevs/jinju-companion-bus/pull/14), [#15](https://github.com/minsdevs/jinju-companion-bus/pull/15), [#17](https://github.com/minsdevs/jinju-companion-bus/pull/17), [#18](https://github.com/minsdevs/jinju-companion-bus/pull/18) |
| MIN-36 | Backend | 채민석 | 서버 실행과 앱 연결 규칙 | 10/06 | 10/06 | [#5](https://github.com/minsdevs/jinju-companion-bus/pull/5) |
| MIN-37 | Data | 김현준 | 실제 버스 API와 차량번호 확인 | 10/06 | 10/10 | [#7](https://github.com/minsdevs/jinju-companion-bus/pull/7) |
| MIN-38 | Mobile | 배희원 | 지도 중심 화면과 버튼 이동 정리 | 10/06 | 10/10 | [#9](https://github.com/minsdevs/jinju-companion-bus/pull/9) |
| MIN-39 | Data | 김현준 | 도착 버스와 실제 차량이 같은지 확인 | 10/07 | 10/10 | [#8](https://github.com/minsdevs/jinju-companion-bus/pull/8) |
| MIN-40 | Backend | 채민석 | DB 구조와 API 약속 정하기 | 10/07~08 | 10/10 | [#6](https://github.com/minsdevs/jinju-companion-bus/pull/6), [#12](https://github.com/minsdevs/jinju-companion-bus/pull/12) |
| MIN-41 | Mobile | 배희원 | 공통 화면과 임시 데이터로 전체 흐름 만들기 | 10/07~08 | 10/14 | [#10](https://github.com/minsdevs/jinju-companion-bus/pull/10), [#26](https://github.com/minsdevs/jinju-companion-bus/pull/26) |
| MIN-42 | Mobile | 배희원 | 휴대폰 설치·실행과 알림 준비 확인 | 10/07~08 | 10/13 | [#16](https://github.com/minsdevs/jinju-companion-bus/pull/16) |
| MIN-43 | Data | 김현준 | 갱신 간격·호출 제한·오래된 정보 확인 | 10/08 | 10/10 | [#11](https://github.com/minsdevs/jinju-companion-bus/pull/11) |
| MIN-44 | Data | 김현준 | 노선·정류장 샘플과 반복 실행 도구 만들기 | 10/12 | 10/13 | [#24](https://github.com/minsdevs/jinju-companion-bus/pull/24), [#28](https://github.com/minsdevs/jinju-companion-bus/pull/28) |
| MIN-45 | Backend | 채민석 | 정류장·노선·버스 비교 API 만들기 | 10/12 | 10/14 | [#19](https://github.com/minsdevs/jinju-companion-bus/pull/19), [#28](https://github.com/minsdevs/jinju-companion-bus/pull/28) |
| MIN-46 | Mobile | 배희원 | 지도·버스 비교·목적지 선택 화면 만들기 | 10/12 | 10/24 | [#27](https://github.com/minsdevs/jinju-companion-bus/pull/27), [#52](https://github.com/minsdevs/jinju-companion-bus/pull/52), [#61](https://github.com/minsdevs/jinju-companion-bus/pull/61) |
| MIN-47 | Backend | 채민석 | 서버 하차 알림과 중복 방지 만들기 | 10/12~14 | 10/12 | [#20](https://github.com/minsdevs/jinju-companion-bus/pull/20), [#22](https://github.com/minsdevs/jinju-companion-bus/pull/22) |
| MIN-48 | Data | 김현준 | GPS 보조 확인과 NFC 사용 조건 조사 | 10/13 | 10/17 | [#25](https://github.com/minsdevs/jinju-companion-bus/pull/25), [#33](https://github.com/minsdevs/jinju-companion-bus/pull/33), [#37](https://github.com/minsdevs/jinju-companion-bus/pull/37), [#38](https://github.com/minsdevs/jinju-companion-bus/pull/38), [#41](https://github.com/minsdevs/jinju-companion-bus/pull/41), [#43](https://github.com/minsdevs/jinju-companion-bus/pull/43) |
| MIN-49 | Backend | 채민석 | 탑승·종료·취소·복구 처리 만들기 | 10/13~14 | 10/14 | [#21](https://github.com/minsdevs/jinju-companion-bus/pull/21) |
| MIN-50 | Mobile | 배희원 | 탑승 안내·GPS·앱 복구 화면 만들기 | 10/13~14 | 10/20 | [#46](https://github.com/minsdevs/jinju-companion-bus/pull/46), [#49](https://github.com/minsdevs/jinju-companion-bus/pull/49) |
| MIN-51 | Mobile | 배희원 | 일반 알림과 알림 눌러 앱 열기 만들기 | 10/13~14 | 10/20 | [#47](https://github.com/minsdevs/jinju-companion-bus/pull/47), [#54](https://github.com/minsdevs/jinju-companion-bus/pull/54) |
| MIN-52 | Data | 김현준 | 차량 연결·남은 정류장 계산 규칙 시험 | 10/13~14 | 10/15 | [#30](https://github.com/minsdevs/jinju-companion-bus/pull/30) |
| MIN-53 | Backend | 채민석 | 평가 저장·가중평균·중복 제출 방지 | 10/15~16 | 10/16 | [#23](https://github.com/minsdevs/jinju-companion-bus/pull/23), [#35](https://github.com/minsdevs/jinju-companion-bus/pull/35) |
| MIN-54 | Mobile | 배희원 | 평가 화면과 입력 보존·재시도 만들기 | 10/15~16 | 10/20 | [#45](https://github.com/minsdevs/jinju-companion-bus/pull/45) |
| MIN-55 | Mobile | 배희원 | 앱·서버 연결과 전체 흐름 확인 | 10/16 | 10/24 | [#42](https://github.com/minsdevs/jinju-companion-bus/pull/42) |
| MIN-56 | Data | 김현준 | 실제 노선에서 차량·GPS·정류장 확인 | 10/14~15 | 10/16 | [#29](https://github.com/minsdevs/jinju-companion-bus/pull/29), [#34](https://github.com/minsdevs/jinju-companion-bus/pull/34), [#36](https://github.com/minsdevs/jinju-companion-bus/pull/36), [#37](https://github.com/minsdevs/jinju-companion-bus/pull/37), [#39](https://github.com/minsdevs/jinju-companion-bus/pull/39), [#40](https://github.com/minsdevs/jinju-companion-bus/pull/40) |
| MIN-57 | Backend | 채민석 | 검증된 데이터를 서버에 연결 | 10/19~20 | 10/22 | [#57](https://github.com/minsdevs/jinju-companion-bus/pull/57) |
| MIN-58 | Mobile | 배희원 | 정리된 화면으로 시연 흐름 확인 | 11/05 | 11/14 | [#50](https://github.com/minsdevs/jinju-companion-bus/pull/50), [#53](https://github.com/minsdevs/jinju-companion-bus/pull/53) |
| MIN-59 | Mobile | 배희원 | 실제 알림·화면 잠금·통신 오류 확인 | 10/19~20 | 10/20 | [#48](https://github.com/minsdevs/jinju-companion-bus/pull/48), [#51](https://github.com/minsdevs/jinju-companion-bus/pull/51), [#55](https://github.com/minsdevs/jinju-companion-bus/pull/55) |
| MIN-60 | Data | 김현준 | 최근 평가 가중치와 5건 기준 시험 | 10/15~16 | 10/16 | [#31](https://github.com/minsdevs/jinju-companion-bus/pull/31), [#35](https://github.com/minsdevs/jinju-companion-bus/pull/35) |
| MIN-61 | Backend | 채민석 | 서버 보안·오류 점검 | 10/21~23 | 10/20 | [#58](https://github.com/minsdevs/jinju-companion-bus/pull/58) |
| MIN-62 | Mobile | 배희원 | 앱 오류·권한 점검 | 10/21~23 | 10/20 | [#56](https://github.com/minsdevs/jinju-companion-bus/pull/56) |
| MIN-63 | Data | 김현준 | 검증 결과·샘플·지원 범위 넘기기 | 10/16 | 10/16 | [#32](https://github.com/minsdevs/jinju-companion-bus/pull/32), [#38](https://github.com/minsdevs/jinju-companion-bus/pull/38), [#44](https://github.com/minsdevs/jinju-companion-bus/pull/44) |
| MIN-64 | Mobile | 배희원 | 선택 기능 짧은 시험 | 10/21~23 | 10/24 | - |
| MIN-65 | Backend | 채민석 | 전체 테스트에서 나온 서버 오류 수정 | 11/02~04 | 11/04 | [#62](https://github.com/minsdevs/jinju-companion-bus/pull/62), [#68](https://github.com/minsdevs/jinju-companion-bus/pull/68) |
| MIN-67 | Mobile | 배희원 | 전체 테스트에서 나온 앱 오류 수정 | 10/26~28 | 10/27 | [#64](https://github.com/minsdevs/jinju-companion-bus/pull/64), [#65](https://github.com/minsdevs/jinju-companion-bus/pull/65) |
| MIN-68 | Platform | 성석환 | 전체 테스트·데모 빌드·최종본 고정 | 11/02~06 | 11/16 | [#66](https://github.com/minsdevs/jinju-companion-bus/pull/66) |
| MIN-69 | Backend | 채민석 | 서버 설명·자료 정리·전달 확인 | 11/09~12 | 11/16 | [#63](https://github.com/minsdevs/jinju-companion-bus/pull/63), [#72](https://github.com/minsdevs/jinju-companion-bus/pull/72) |
| MIN-73 | Mobile | 배희원 | Android 빌드·설치와 2주 차 기본 흐름 확인 | 10/21~23 | 10/24 | [#61](https://github.com/minsdevs/jinju-companion-bus/pull/61) |
| MIN-74 | 공통 | 채민석 | 중간발표 자료·중간보고서·시연 준비 | 10/24~27 | 10/29 | [#59](https://github.com/minsdevs/jinju-companion-bus/pull/59) |
| MIN-75 | 공통 | 채민석 | 일정 연장 반영(데모 기준) | 10/31 | 11/04 | [#67](https://github.com/minsdevs/jinju-companion-bus/pull/67) |
| MIN-76 | Mobile | 배희원 | 시연용 사용자 화면(UI/UX) 정리 | 11/02~04 | 11/13 | [#69](https://github.com/minsdevs/jinju-companion-bus/pull/69), [#71](https://github.com/minsdevs/jinju-companion-bus/pull/71) |
| MIN-77 | 공통 | 채민석 | 시연용 UI 개편·탑승 중 상단 표시(Android) | 12/01 | 12/03 | [#75](https://github.com/minsdevs/jinju-companion-bus/pull/75) |
| MIN-78 | Mobile | 김현준 | 경로 찾기 흐름 재구성(출발 → 도착 → 버스) | 12/03~04 | 12/04 | [#76](https://github.com/minsdevs/jinju-companion-bus/pull/76) |
| MIN-79 | Mobile | 김현준 | 지도 연동과 내 위치 기준 거리 표시 | 12/04 | 12/04 | [#76](https://github.com/minsdevs/jinju-companion-bus/pull/76) |
| MIN-80 | Backend | 김현준 | 실시간 도착 연동과 차량 번호로 탑승 차량 확정 | 12/03~04 | 12/04 | [#76](https://github.com/minsdevs/jinju-companion-bus/pull/76) |
| MIN-81 | Backend | 김현준 | TAGO 버스 위치로 탑승 중 진행 정보 제공 | 12/04 | 12/04 | [#76](https://github.com/minsdevs/jinju-companion-bus/pull/76) |
| MIN-82 | Mobile | 김현준 | 탑승·하차·평가 흐름 다듬기와 평가 사유 확정 | 12/04 | 12/04 | [#76](https://github.com/minsdevs/jinju-companion-bus/pull/76) |
| MIN-83 | Data | 김현준 | 진주 전체 노선·정류장 데이터와 LIVE 시연 환경 준비 | 12/04 | 12/04 | [#76](https://github.com/minsdevs/jinju-companion-bus/pull/76) |
| MIN-84 | 공통 | 채민석 | 최종발표용 README·저장소 문서 정리 | 12/04 | 12/04 | [#77](https://github.com/minsdevs/jinju-companion-bus/pull/77) |
| MIN-85 | 공통 | 채민석 | 최종발표 PPT 초안(12/9 발표) | 12/04 | 12/04 | - |
| MIN-86 | 공통 | 채민석 | 최종보고서 초안(12/17 제출) | 12/04 | 12/04 | - |
| MIN-87 | 공통 | 채민석 | 저장소 공개와 작업 기록·발표 자료 링크 정리 | 12/05 | 12/05 | [#78](https://github.com/minsdevs/jinju-companion-bus/pull/78), [#79](https://github.com/minsdevs/jinju-companion-bus/pull/79), [#80](https://github.com/minsdevs/jinju-companion-bus/pull/80) |
