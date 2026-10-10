# 모바일 DEMO 화면 실행

희원 / mobile / MIN-41 · 2026-10-08

지도 홈부터 평가까지 RN/Expo 화면을 임시 데이터로 확인한다. 화면 위의 DEMO 표시와 시험 상태 버튼으로 정상·0/4/5건·로딩·빈값·API 실패·오프라인·차량 불확실·오래된 정보를 전환한다. 서버 요청, 실제 지도, 위치 조회, 기기 알림은 연결하지 않았다.

## 설치와 실행

Node 24와 pnpm 11을 사용한다. 이 PC에서 확인한 버전은 Node 24.19.0, pnpm 11.19.0, Expo 57.0.27, React 19.2.3, RN 0.86.3, TypeScript 5.9.3이다. [Expo 공식 최소 TypeScript 템플릿](https://docs.expo.dev/more/create-expo/)의 호환 의존성을 기준으로 했다. 기기 서명·네이티브 설정·개발 빌드는 MIN-42에서 확인한다.

```sh
cd mobile
pnpm install --frozen-lockfile
pnpm web
```

현재 PC에는 node/npm이 PATH에 없으므로 Codex 번들 런타임으로 실행했다. 새 터미널에서도 같은 환경을 쓰려면 다음을 먼저 실행한다. 개인 PC의 경로이며 다른 PC에서는 본인의 Node/pnpm 설치를 사용한다.

```sh
export PATH="/Users/baehuiwon/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin:/Users/baehuiwon/.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/fallback:$PATH"
```

브라우저에서 내 위치/알림 권한 안내를 눌러도 OS 권한을 요청하지 않는다. 설명 화면에서 허용·거부 시험을 고르는 Mock이다. 실행 중 입력은 메모리에만 보존되며 앱 종료·페이지 새로고침 후 복구는 MIN-50/54에서 구현한다.

## 눌러볼 순서

1. 정류장 변경 → 빈 목록: 정류장 이름과 “현재 도착 정보가 없어요”·새로고침·정류장 변경을 확인한다. 방향 메뉴는 없어야 한다. 새로고침 → 이 방향 버스 보기. 0/4/5건을 바꿔 평균 공개와 회색 별을 비교한다.
2. 후보 선택 → 목적지. 탑승 위치인 14번째를 선택해 오류를 확인하고 15번째 또는 같은 이름의 이후 43번째를 선택한다. 직접 찾기는 이름 검색을 지원하며 실제 지도 선택은 후속 구현이다.
3. 목적지 확인 → 탑승했어요. 목적지 변경 후 뒤로 가면 원래 목적지를 유지한다. 시스템 뒤로는 탑승을 종료하지 않는다.
4. 알림 권한 안내 → 거부 시험 → 권한 요청 시험. 수동 확인 안내를 확인한다.
5. 하차했어요 → 하차 완료. 중간 하차도 COMPLETED로 평가에 진입한다. 잘못 탄 버스 취소는 CANCELLED로 구분한다.
6. 3점을 고르고 제출해 사유 누락을 확인한다. 기타를 선택해 짧은 글 입력 후 오프라인 상태에서 제출한다. 입력이 유지되면 연결 복구 후 재시도 준비 → 평가 제출로 DEMO 결과를 확인한다.
7. 평가 건너뛰기는 홈으로 이동하며 같은 실행 중 평가 이어쓰기가 가능하다. 새 버스를 선택하면 이전 평가 입력을 새 이용에 가져오지 않는다.

실제 시안 기준은 [MIN-38 PR #9의 화면 흐름](https://github.com/minsdevs/jinju-companion-bus/blob/59b3134/mobile/SCREEN_FLOW.md)이다. MIN-38은 팀원 흐름 확인이 남아 있으므로 이 구현도 후속 수정할 수 있다.

## 계약과 검사

`src/api.generated.ts`는 저장소 contracts/openapi.yaml 1.0.0에서 생성했다. 노선·정류장·사유는 계약 예시를 사용하고 sourceMode는 DEMO다. 0/4/5건·방향 미확인·탑승 위치 미확인은 시험 변형이다. 관측 시각은 원칙적으로 null이며 오래된 정보 시험만 명시적인 시연 시각을 사용한다. 차량 확인·점수·시각은 실제 지원 근거가 아니다.

```sh
pnpm run contract:generate
pnpm run typecheck
pnpm test
pnpm run export:web
pnpm peers check
```

계약 변경 시 생성 파일을 다시 만들고 fixtures·타입·실제 화면을 확인한다. 계약 원본은 backend 소유이며 MIN-40에서 mobile 필수 호환 수정 승인을 받아 함께 반영했다. LIVE typed HTTP client·설치 토큰 보안 저장은 아직 없으며 실제 서버 연결로 오인하지 않는다.

## 실제 확인과 남은 검증

- 2026-10-10 계약 v1 검증: typecheck·테스트 13개·웹 export 통과. null 방향·탑승 위치·다른 노선/방향 후보 거부, 선택한 occurrence 기준 목적지 순서, 취소/하차·입력 검증·재시도를 확인했다. 예시 복사·문구 고정·권한 Mock 자체를 비교하는 테스트는 제거했다.
- Chrome 320px 실제 화면에서 미확인 방향/탑승 위치의 메뉴와 선택 차단, 정상 탑승·하차·평가, 잘못된 목적지, 오프라인 입력 보존/DEMO 재시도를 확인했다. 페이지 오류 0건. 기존 PR #10의 12단계 흐름 대조는 웹 DEMO 범위다.
- 화면 캡처: [평가 4건](evidence/four-ratings-320.jpg), [알림 거부](evidence/permission-denied-320.jpg), [평가 입력 보존](evidence/offline-rating-320.jpg), [DEMO 평가 결과](evidence/completed-320.jpg). 캡처는 스크롤 위치의 화면이며 전체 사용 흐름의 완료 증거를 대신하지 않는다.
- 미검증: iOS/Android 설치·실기기·OS 큰 글자·화면 안전 영역, 실제 권한·GPS·지도·알림, 서버 통신, 앱 재실행 입력 복구, 모든 화면/상태 조합의 시각 검사. 큰 글자 검증 전 지원 완료로 표시하지 않는다.
- 제약: 시험 노선/방향은 한 묶음. 방향과 탑승 occurrence가 확인된 후보만 메뉴/선택을 제공한다. 미확인 또는 빈 목록은 정류장 유지·새로고침·정류장 변경으로 복구한다. 선택 이후 목적지는 선택한 탑승 occurrence를 기준으로 검사한다. 사유는 v1에서 OTHER만 유지하며 추가 목록과 상세 사유 집계는 MIN-53/54에서 다룬다.

MIN-41은 독립 가능한 Mock 준비를 진행한 상태다. MIN-38 확인·계약 대조·위 미검증·본인 diff 확인·main 반영까지 확인하기 전 Done으로 처리하지 않는다. MIN-42는 이 실행 환경을 기반으로 기기 설치·서명·알림 준비를, MIN-46/50/51/54는 지도·복구·알림·평가 보존을 이어간다. Actions·자동 CI·유료 빌드는 추가하지 않았다.

재현: 정류장 변경에서 방향 미확인·탑승 위치 미확인을 선택하면 메뉴가 없어야 한다. 정상→이 방향 버스 보기 후 같은 시험 상태로 바꾸면 후보 선택 버튼이 비활성화되어야 한다. 평가 상세 열기는 탑승 선택을 바꾸지 않는다. 기존 빈 도착 목록 증거는 [화면](evidence/empty-arrivals.png)을 참고한다.
