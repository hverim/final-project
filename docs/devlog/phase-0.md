# Phase 0 — 환경 구성

- 기간: 2026-11-27
- 상태: 완료
- 커밋: Phase 0 초기 커밋 (`git log --oneline -- docs/devlog/phase-0.md` 로 확인)

## 목표
빈 Spring Boot 앱이 Docker Compose의 MySQL·Redis에 연결되어 기동되고, Testcontainers 기반 통합 테스트 환경을 준비한다.

## 확정된 버전과 호환성 확인 결과

| 항목 | 버전 | 확인 방법 / 근거 |
|---|---|---|
| Java | 21 LTS (Amazon Corretto 21.0.12.1) | 로컬에 이미 설치됨. Gradle Toolchain으로 고정 |
| Spring Boot | 4.1.3 | start.spring.io 메타데이터 기준 4.1 라인 최신 GA. 4.2.0은 갓 출시되어 제외. 3.5.x는 OSS 지원 종료(2026-06-30) |
| Gradle | 9.9.2 (Wrapper) | Initializr 생성값. 로컬 기본 JDK 27에서도 실행됨 |
| jjwt | 0.13.0 + `jjwt-gson` | Maven Central 최신(2025-08-20). 릴리스 노트에 Jackson 3 지원 언급 없음 → Jackson 2 기반 `jjwt-jackson` 대신 Gson 모듈 사용 |
| Flyway | 12.4.0 (Boot 관리) + `flyway-mysql` | Boot 4는 `spring-boot-starter-flyway` 별도 starter 필요 |
| Testcontainers | Boot 관리(2.x 계열) | 모듈명 `testcontainers-mysql`, `testcontainers-junit-jupiter` (Initializr 생성값) |
| MySQL | 8.4 (`mysql:8.4`) | compose와 테스트 컨테이너 동일 |
| Redis | 7.4 (`redis:7.4-alpine`) | AOF everysec, maxmemory 256mb, noeviction 확인 |
| Docker | Colima + Docker CLI 29.5.2 + Compose 5.8.0 | Homebrew 설치 |

## 생성·변경한 파일
- `build.gradle`, `settings.gradle`, Gradle Wrapper
- `docker-compose.yml`, `.env.example`, `.gitignore`(비밀 파일 패턴 추가)
- `src/main/resources/application.yml`, `application-local.yml`, `application-prod.yml`
- `src/main/resources/db/migration/V1__create_member.sql`
- `src/test/java/com/example/auth/support/TestcontainersConfiguration.java`, `IntegrationTestSupport.java`
- `src/test/java/com/example/auth/AuthApplicationTests.java`
- `docs/plan.md`(최종 계획서 v1.0), `README.md`(빠른 시작만, 전체는 Phase 6)

## 테스트 결과
`./gradlew clean test` — **4 tests, 0 failures**

| 테스트 | 검증 내용 |
|---|---|
| `contextLoads` | MySQL·Redis 컨테이너 연결 상태로 컨텍스트 기동 |
| `flywayCreatesMemberTable` | Flyway V1 적용, `member` 주요 컬럼 존재, `ddl-auto: validate` 통과 |
| `memberTableRejectsInconsistentIdentity` | LOCAL 회원인데 password 가 NULL 이면 `ck_member_identity` CHECK 제약 위반 |
| `redisIsReachable` | Redis 읽기/쓰기 |

수동 확인
- `docker compose up -d` → mysql·redis 모두 healthy
- `./gradlew bootRun`(local 프로파일) → Flyway `Successfully applied 1 migration`, `Started AuthApplication`
- `GET /` → 401 (Spring Security 기본 보호 동작, Phase 1에서 SecurityConfig로 대체)
- 기동 로그에 `.env` 비밀값이 출력되지 않음을 스크립트로 확인

## 트러블슈팅

### 1. MySQL CHECK 위반이 `DataIntegrityViolationException`이 아님
- 증상: CHECK 제약 테스트가 `UncategorizedSQLException`으로 실패
- 원인: MySQL CHECK 위반 오류 코드 3819가 Spring의 기본 SQL 오류 코드 매핑에 없음. (UNIQUE 위반 1062는 `DuplicateKeyException`으로 정상 매핑)
- 해결: 테스트는 상위 타입 `DataAccessException` + 제약 이름으로 검증. CHECK 위반은 엔티티 정적 팩토리가 막아야 하는 **프로그램 버그**이므로 사용자 응답으로 변환하지 않는다. Phase 1의 중복 가입 처리는 UNIQUE(1062) 기준으로 작성

### 2. 앱이 컨테이너가 아닌 다른 MySQL에 접속 (`Access denied for user 'auth'@'localhost'`)
- 증상: bootRun 시 Flyway 접속 실패
- 원인: 로컬에 네이티브 MySQL(`/usr/local/mysql`)이 이미 3306 포트를 사용 중. 그래서 Colima가 3306을 포워딩하지 못했고 앱이 네이티브 MySQL에 접속함. 컨테이너로 들어온 연결이라면 호스트가 `localhost`로 표시되지 않는다는 점이 단서
- 해결: 컨테이너의 호스트 포트를 `.env`의 `MYSQL_PORT`(기본 3307)로 설정 가능하게 변경. 기존 MySQL은 건드리지 않음
- 확인 명령: `lsof -nP -iTCP:3306 -sTCP:LISTEN`, `ps aux | grep mysqld`

### 3. Testcontainers가 Colima에서 Ryuk 컨테이너 기동 실패
- 증상: `error while creating mount source path '/Users/.../.colima/default/docker.sock'`
- 원인: Testcontainers의 정리용 컨테이너(Ryuk)가 호스트의 소켓 경로를 VM 안에서 마운트하려 함
- 해결:
  - `~/.testcontainers.properties` 에 `docker.host=unix://$HOME/.colima/default/docker.sock`
  - 환경변수 `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock` (properties 파일 키로는 적용되지 않아 **환경변수로만** 설정 가능)

### 4. `updateDaemonJvm` 실패
- 증상: `No toolchain download repositories configured`
- 원인: Gradle 데몬 JVM 고정 기능은 toolchain 다운로드 저장소 설정이 필요
- 결론: Gradle은 JDK 27에서도 실행되고 컴파일·테스트는 Toolchain(21)으로 수행되므로 데몬 고정은 생략

## 학습 내용
- **Gradle Toolchain**: Gradle을 실행하는 JVM과 코드를 컴파일·테스트하는 JVM은 다를 수 있다. Toolchain이 로컬에 설치된 JDK 21을 찾아 사용한다.
- **Spring Boot 4 모듈화**: Flyway, WebMVC 등 기능별 starter와 `*-test` starter가 분리되었다.
- **`ddl-auto: validate` + Flyway**: 테이블은 SQL 파일로만 만들고 JPA는 검증만 한다. 엔티티가 없을 때도 기동 가능하다.
- **DB 제약으로 데이터 정합성 보장**: UNIQUE(중복 방지), CHECK(로그인 방식별 필수 컬럼)를 DB에 두어 애플리케이션 버그가 있어도 잘못된 데이터가 저장되지 않게 했다.
- **`@ServiceConnection`**: 테스트 컨테이너의 접속 정보를 `spring.datasource.*` 설정 없이 자동 연결한다.
- **`spring.config.import: optional:file:.env[.properties]`**: Spring Boot가 `.env` 파일을 프로퍼티로 읽게 한다.
- **Redis `noeviction`**: 메모리가 차면 키를 조용히 지우는 대신 쓰기를 실패시킨다. 토큰 상태가 사라지면 보안 판단이 틀어지므로 명시적 실패(503)가 더 안전하다.

## 다음 Phase로 넘기는 사항
- Spring Security 기본 설정(전체 401)은 Phase 1의 `SecurityConfig`로 교체
- 네이버·카카오 개발자 콘솔 등록은 사용자가 직접 진행(Phase 5 전까지): Redirect URI `http://localhost:8080/login/oauth2/code/{naver|kakao}`, 네이버 테스터 등록
- Phase 1의 중복 가입 처리는 `DuplicateKeyException`(UNIQUE 1062) 기준으로 작성
