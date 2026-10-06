# Backend

진주동행버스 서버입니다. 담당: 민석(backend).

**현재 상태 (MIN-36, 2026-10-06):** 서버 실행, 공개 health, `/api/**` 인증 거부까지만 있습니다. DB·실제 API·토큰 발급은 아직 없습니다. API 초안은 [docs/API_DRAFT.md](docs/API_DRAFT.md)에 있습니다.

## 준비물

- JDK 17 이상 (Gradle 실행용). 서버 자체는 **Java 21**로 빌드되며, PC에 21이 없으면 첫 실행 때 Gradle이 자동으로 내려받습니다.
- 별도 Gradle 설치는 필요 없습니다. 저장소의 `gradlew`를 사용합니다.

## 실행과 확인

모든 명령은 `backend/` 폴더에서 실행합니다. Windows는 `./gradlew` 대신 `gradlew.bat`을 사용합니다.

```bash
cd backend
./gradlew test       # 자동 테스트
./gradlew bootRun    # 서버 실행 (http://localhost:8080, 종료는 Ctrl+C)
```

서버를 켠 상태에서 다른 터미널로 확인합니다.

```bash
# 1) health: 200과 "status":"UP"
curl -i http://localhost:8080/health

# 2) 토큰 없이 API 호출: 401과 UNAUTHORIZED
curl -i http://localhost:8080/api/v1/rides/1

# 3) 잘못된 토큰 형식: 401과 "인증 토큰 형식이 올바르지 않습니다."
curl -i -H "Authorization: Bearer abc" http://localhost:8080/api/v1/rides/1
```

기대 응답 예시:

```text
GET /health          → 200 {"groups":["liveness","readiness"],"status":"UP"}
GET /api/... (토큰 X) → 401 {"code":"UNAUTHORIZED","message":"인증 토큰이 필요합니다."}
```

거부된 요청은 서버 로그에 `Rejected API request: reason=missing|malformed|unknown`으로 남습니다. 토큰 값은 기록하지 않습니다.

포트를 바꾸려면 `SERVER_PORT=9090 ./gradlew bootRun`처럼 실행합니다. 환경변수 목록은 [.env.example](.env.example)을 참고합니다.

## 구조

| 경로 | 내용 |
| --- | --- |
| `src/main/java/.../JinjuBusApplication.java` | 서버 시작점 |
| `src/main/java/.../auth/` | 설치 토큰 인증 필터(`/api/*`)와 토큰 확인 인터페이스 |
| `src/main/java/.../common/ApiError.java` | 공통 오류 응답 `{code, message}` |
| `src/main/resources/application.properties` | 포트·health 설정 |
| `docs/API_DRAFT.md` | API·오류·토큰 흐름 초안 (DRAFT) |
