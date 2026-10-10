# Backend

진주동행버스 서버입니다. 담당: 민석(backend).

**현재 상태 (MIN-40, 2026-10-10):** 서버 실행, 공개 health, PostgreSQL DB 구조(Flyway migration), 익명 설치 등록·토큰 확인과 API 계약 v1 대조를 완료했습니다. 정류장·탑승·평가 API 구현과 LIVE 지원은 후속 이슈이며 완료된 기능이 아닙니다.

- API 계약(원본): [`contracts/openapi.yaml`](../contracts/openapi.yaml) · 읽는 법: [docs/API_CONTRACT.md](docs/API_CONTRACT.md)
- DB 구조: [docs/ERD.md](docs/ERD.md)

## 준비물

- JDK 17 이상 (Gradle 실행용). 서버 자체는 **Java 21**로 빌드되며, PC에 21이 없으면 첫 실행 때 Gradle이 자동으로 내려받습니다.
- 별도 Gradle 설치는 필요 없습니다. 저장소의 `gradlew`를 사용합니다.
- **Docker** (Docker Desktop 등, 실행 중이어야 함). 테스트와 `bootTestRun`이 빈 PostgreSQL을 Docker로 띄웁니다.

## 실행과 확인

모든 명령은 `backend/` 폴더에서 실행합니다. Windows는 `./gradlew` 대신 `gradlew.bat`을 사용합니다.

```bash
cd backend
./gradlew test          # 자동 테스트 (Docker 필요)
./gradlew bootTestRun   # 서버 실행 + 임시 DB (http://localhost:8080, 종료는 Ctrl+C, 종료하면 DB 내용도 사라짐)
```

실제 DB에 연결할 때는 환경변수 `SPRING_DATASOURCE_URL`·`SPRING_DATASOURCE_USERNAME`·`SPRING_DATASOURCE_PASSWORD`를 넣고 `./gradlew bootRun`을 실행합니다. 서버가 시작하면서 migration을 적용합니다. DB 비밀번호는 저장소·채팅에 남기지 않습니다.

서버를 켠 상태에서 다른 터미널로 확인합니다.

```bash
# 1) health: 200과 "status":"UP"
curl -i http://localhost:8080/health

# 2) 토큰 없이 API 호출: 401과 UNAUTHORIZED
curl -i http://localhost:8080/api/v1/rides/1

# 3) 잘못된 토큰 형식: 401과 "인증 토큰 형식이 올바르지 않습니다."
curl -i -H "Authorization: Bearer abc" http://localhost:8080/api/v1/rides/1

# 4) 설치 등록: 201과 installationId·token (token은 이번 한 번만 보임)
curl -i -X POST http://localhost:8080/api/v1/installations

# 5) 받은 token으로 호출: 401이 아니면 인증 통과 (ride API는 아직 없어 404)
curl -i -H "Authorization: Bearer <위에서 받은 token>" http://localhost:8080/api/v1/rides/1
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
| `src/main/java/.../auth/` | 설치 토큰 인증 필터(`/api/*`, 설치 등록만 예외)와 토큰 확인 인터페이스 |
| `src/main/java/.../installation/` | 설치 등록 API, 토큰 발급·해시, DB 토큰 확인 |
| `src/main/resources/db/migration/` | DB migration(`V1__...sql`)과 권한 회수 콜백(`afterMigrate.sql`) |
| `src/test/.../contract/` | `contracts/openapi.yaml` 계약 테스트 |
| `src/main/java/.../common/ApiError.java` | 공통 오류 응답 `{code, message}` |
| `src/main/resources/application.properties` | 포트·health·DB(Flyway) 설정 |
| `docs/API_CONTRACT.md` | API 계약 안내·결정·미확정 목록 |
| `docs/ERD.md` | DB 구조와 접근 경계 |
