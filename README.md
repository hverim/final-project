# Auth Toy — Spring Boot JWT · RTR · OAuth2

Spring Boot 입문자가 일반 로그인, JWT, Refresh Token Rotation, Redis 블랙리스트, 네이버·카카오 OAuth2 로그인을 직접 구현하며 인증·인가와 보안 설계를 학습하는 토이 프로젝트입니다.

> 현재 진행 상황: **Phase 1 완료** (일반 회원가입·로그인). 전체 계획은 [`docs/plan.md`](docs/plan.md), 단계별 기록은 [`docs/devlog/`](docs/devlog/)에 있습니다. README 전체 내용은 Phase 6에서 작성합니다.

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

### API 직접 호출 (curl)
```bash
curl -s -H 'Content-Type: application/json' -H 'X-Requested-With: XMLHttpRequest' -H 'Origin: http://localhost:8080' \
  -d '{"username":"alice_01","password":"password123","email":"alice@example.com"}' \
  http://localhost:8080/api/auth/signup
```
헤더는 각각 `-H '...'`로 따옴표를 붙여 전달합니다(zsh는 따옴표 없는 변수를 공백으로 나누지 않습니다). `Origin`과 `X-Requested-With`는 Phase 3부터 필수입니다.

## 비밀정보 관리
- 실제 값은 `.env`(gitignore 대상)에만 둡니다. 저장소에는 `.env.example`과 `${ENV}` 참조만 있는 설정 파일이 커밋됩니다.
- 운영 프로파일(`prod`)은 모든 접속 정보를 배포 환경 변수로 주입합니다.

## 설계 결정 기록
전체 내용은 Phase 6에서 정리합니다. Phase별로 결정이 생길 때마다 여기에 추가합니다.

| # | 결정 | 대안 | 선택 이유 | 잔여 위험 |
|---|---|---|---|---|
| D1 | 로그인 실패는 사유와 무관하게 **같은 401 `LOGIN_FAILED`**. 소셜·탈퇴 회원도 "없는 회원"으로 처리 | 사유별 메시지, 탈퇴 회원은 `DisabledException` | 상태 코드·본문·응답 시간 차이로 계정 존재가 드러나지 않게 함. Security의 더미 해시 비교는 "없는 회원" 경로에만 적용되므로 모든 실패를 그 경로로 모음 | 탈퇴 회원이 "탈퇴한 계정"이라는 안내를 받지 못함 |
| D2 | 비밀번호 상한을 **UTF-8 72바이트**로 검증(가입·로그인 모두) | 글자 수 제한(`@Size`), 사전 해시(SHA-256 후 BCrypt) | BCrypt는 72바이트까지만 쓰고 Security 6.3+는 초과 입력에 예외를 던짐. 사전 해시는 구현 실수 위험이 더 큼 | 긴 패스프레이즈 사용자는 72바이트 안으로 줄여야 함 |
| D3 | 아이디 중복은 필드별(`USERNAME_DUPLICATED`), 이메일 중복은 사유 비공개(`SIGNUP_REJECTED`) | 둘 다 단일 메시지 | 아이디는 `check-username`으로 어차피 공개됨. 이메일 가입 여부는 비공개 | 아이디 대량 조회 → Phase 4 IP rate limit으로 완화 예정 |
| D4 | 중복 방지는 exists 조회 + **DB UNIQUE 제약**, 위반은 제약 이름으로 오류 코드 결정 | 비관적 락, 분산 락 | 락 없이 DB가 정합성을 보장. 동시 가입 10건 중 1건만 성공함을 테스트로 확인 | 제약 이름 변경 시 매핑도 함께 바꿔야 함(테스트가 잡음) |
