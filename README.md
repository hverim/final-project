# Auth Toy — Spring Boot JWT · RTR · OAuth2

Spring Boot 입문자가 일반 로그인, JWT, Refresh Token Rotation, Redis 블랙리스트, 네이버·카카오 OAuth2 로그인을 직접 구현하며 인증·인가와 보안 설계를 학습하는 토이 프로젝트입니다.

> 현재 진행 상황: **Phase 0 완료** (환경 구성). 전체 계획은 [`docs/plan.md`](docs/plan.md), 단계별 기록은 [`docs/devlog/`](docs/devlog/)에 있습니다. README 전체 내용은 Phase 6에서 작성합니다.

## 기술 스택
Java 21 · Spring Boot 4.1.3 · Gradle 9.9 · Spring Security · Spring Data JPA · Flyway · MySQL 8.4 · Redis 7.4 · jjwt 0.13 · Testcontainers · Docker Compose

## 빠른 시작

### 사전 요구사항
- JDK 21 (Gradle Toolchain이 자동으로 찾음)
- Docker 런타임 (Docker Desktop, OrbStack, Colima 중 하나)

### 실행
```bash
cp .env.example .env          # 값 채우기 (비밀번호, 키는 openssl rand -base64 48 등으로 생성)
docker compose up -d          # MySQL(호스트 포트 3307), Redis(6379)
./gradlew bootRun             # 기본 프로파일: local
```

### 테스트
```bash
./gradlew test                # Testcontainers가 MySQL/Redis 컨테이너를 직접 띄움
```

### Colima 사용 시 Testcontainers 설정
```bash
# ~/.testcontainers.properties
docker.host=unix:///Users/<you>/.colima/default/docker.sock

# 셸 설정(~/.zshrc 등)
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

## 비밀정보 관리
- 실제 값은 `.env`(gitignore 대상)에만 둡니다. 저장소에는 `.env.example`과 `${ENV}` 참조만 있는 설정 파일이 커밋됩니다.
- 운영 프로파일(`prod`)은 모든 접속 정보를 배포 환경 변수로 주입합니다.
