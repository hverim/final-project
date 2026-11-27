# Phase 1 — 일반 회원가입·로그인

- 기간: 2026-11-27
- 상태: 완료
- 커밋: Phase 1 커밋 (`git log --oneline -- docs/devlog/phase-1.md` 로 확인)

## 목표
가입하고 아이디·비밀번호로 인증한다(토큰 없음). 로그인 실패 응답은 계정이 있는지와 무관하게 항상 같다.

## 구현 내용

| 영역 | 파일 | 요점 |
|---|---|---|
| 예외 | `global/exception/ErrorCode`, `BusinessException`, `FieldValidationException`, `ErrorResponse`, `GlobalExceptionHandler` | 공통 오류 형식 `{code, message, errors[]}`. 입력값(rejectedValue)은 응답에 넣지 않음 |
| 도메인 | `member/entity/Member` + enum `Role`, `LoginType`, `Provider`, `MemberStatus` | 생성자를 닫고 정적 팩토리 `createLocal` / `createSocial`만 공개. 닉네임 제어문자 제거, 코드 포인트 단위로 50자 자르기 |
| 저장소 | `member/repository/MemberRepository` | `findByUsername`, `existsByUsername`, `existsByEmail`, `findByProviderAndProviderId` |
| 가입 | `member/service/MemberService`, `member/dto/SignupRequest`, `UsernamePolicy` | exists 검사 → BCrypt → `saveAndFlush`. UNIQUE 위반은 제약 이름으로 409 코드 결정 |
| 검증 | `global/validation/MaxBytes`, `MaxBytesValidator`, `InputNormalizer` | 비밀번호 UTF-8 72바이트 상한. 아이디·이메일은 공백 제거 + 소문자 |
| 인증 | `global/security/CustomUserDetailsService`, `MemberPrincipal`, `JsonAuthenticationEntryPoint`, `JsonAccessDeniedHandler`, `ErrorResponseWriter` | LOCAL·ACTIVE 회원만 조회, 나머지는 모두 "없는 회원" |
| 보안 설정 | `global/config/SecurityConfig`, `WebConfig` | apiChain(`@Order(2)`), webChain(`@Order(3)`), BCrypt, `ProviderManager(DaoAuthenticationProvider)`, `/` → `/login.html` |
| API | `auth/controller/AuthController`, `member/controller/MemberController` | `POST /api/auth/signup`(201), `POST /api/auth/login`(200 `{memberId}`), `GET /api/members/check-username` |
| 화면 | `static/login.html`, `signup.html`, `fail.html`, `css/style.css`, `js/api.js`, `login.js`, `signup.js`, `fail.js` | 인라인 스크립트 없음(Phase 6 CSP 대비), 출력은 `textContent`만, 요청에 `X-Requested-With` 미리 부착 |

### API 요약
| 요청 | 성공 | 실패 |
|---|---|---|
| `POST /api/auth/signup` | 201 `{memberId}` | 400 `INVALID_INPUT`(필드 오류) · 409 `USERNAME_DUPLICATED` · 409 `SIGNUP_REJECTED`(이메일 중복, 사유 비공개) |
| `POST /api/auth/login` | 200 `{memberId}` | 400 `INVALID_INPUT` · 401 `LOGIN_FAILED`(모든 인증 실패 공통) |
| `GET /api/members/check-username?username=` | 200 `{available}` | 400 `INVALID_INPUT` |
| 그 외 `/api/**` | - | 401 `UNAUTHORIZED` JSON (리다이렉트 없음) |
| 허용 목록 밖 정적 경로, GET/HEAD 외 메서드 | - | 403 |

## 테스트 결과
`./gradlew clean test` — **35 tests, 0 failures** (Phase 0의 4개 포함)

| 테스트 클래스 | 수 | 핵심 시나리오 |
|---|---|---|
| `MemberTest` | 5 | 팩토리별 필수·금지 컬럼, 소셜 이메일이 `email` 컬럼에 들어가지 않음, 기본 닉네임, 제어문자 제거·이모지 자르기 |
| `PasswordLengthPolicyTest` | 2 | BCrypt가 73바이트에서 예외를 던짐(상한이 필요한 이유), 한글 24자 통과 / 25자 거부 |
| `TimingAttackProtectionTest` | 1 | 없는 아이디도 비밀번호 비교가 1회 실행되고, 예외는 `BadCredentialsException` |
| `SignupApiTest` | 10 | 201 + BCrypt 해시(`$2a$10$…`), 대소문자 정규화, 아이디/이메일 중복 409, 소셜 `provider_email`은 가입을 막지 않음, 400 필드 오류(값 비노출), 75바이트 비밀번호 400, 잘못된 JSON 400, check-username |
| `LoginApiTest` | 5 | 정상 200 + `Cache-Control: no-store`, **틀린 비밀번호·없는 아이디·소셜 회원·탈퇴 회원의 응답 본문이 바이트 단위로 동일**, 73바이트 비밀번호 400(500 아님) |
| `SignupConcurrencyTest` | 3 | **10스레드 동시 가입 → 1건만 성공, 나머지 9건 모두 409**(아이디·이메일 각각), UNIQUE 위반 → 제약 이름별 오류 코드 변환 |
| `SecurityChainTest` | 5 | 정적 페이지 200, `/` 리다이렉트, 허용 목록 밖·POST 403, 보호 API JSON 401, API 응답에 세션 쿠키 없음 |

**테스트 자체 검증**
- 동시성 테스트 로그에 `Duplicate entry`가 20회 기록됨 → exists 검사만이 아니라 DB UNIQUE 제약 경로까지 실제로 실행됨을 확인
- `LoginRequest`에서 `@MaxBytes(72)`를 지우면 `passwordLongerThan72BytesReturns400NotServerError`가 실패함을 확인한 뒤 되돌림(테스트가 회귀를 잡는지 확인)

**수동 확인** (`./gradlew bootRun`, compose MySQL·Redis)
- curl: 가입 201 → 아이디 중복 409 `USERNAME_DUPLICATED` → 이메일 중복 409 `SIGNUP_REJECTED` → 로그인 200 → 틀린 비밀번호와 없는 아이디 모두 같은 401
- 정적 페이지: `/` 302, `login.html`·`signup.html`·`fail.html`·`js/*` 200, `/secret` 403
- 기동 로그: 비밀번호·아이디가 출력되지 않음, Spring Boot 기본 임시 비밀번호(`generated security password`) 출력 없음
- 브라우저 화면 확인(가입 → 로그인 → 실패 시 `fail.html`)은 사용자가 직접 확인 예정

## 트러블슈팅

### 1. 계획서의 `DataIntegrityViolationException` vs Phase 0 기록의 `DuplicateKeyException`
- 증상: 두 문서가 중복 가입 예외 타입을 다르게 적고 있었음
- 원인: Phase 0은 `JdbcTemplate` 경로(SQL 오류 코드 1062 → `DuplicateKeyException`). JPA 경로는 Hibernate의 `ConstraintViolationException`을 Spring이 `DataIntegrityViolationException`으로 변환함
- 해결: 서비스는 상위 타입 `DataIntegrityViolationException`을 잡고 `getMostSpecificCause()` 메시지의 제약 이름(`uk_member_username` / `uk_member_email`)으로 오류 코드를 정한다. 알 수 없는 제약 위반은 버그이므로 그대로 던져 500. `SignupConcurrencyTest.uniqueViolationIsTranslatedByConstraintName`이 실제 MySQL 예외로 검증

### 2. 탈퇴 회원을 `DisabledException`으로 처리하면 응답 시간으로 존재가 드러남
- 원인: `DaoAuthenticationProvider`는 계정 상태 검사(`preAuthenticationChecks`)를 비밀번호 비교보다 먼저 한다. 탈퇴 회원은 BCrypt 비교 없이 즉시 실패해 "없는 아이디"(더미 해시와 비교)보다 빠르게 응답한다
- 해결: `CustomUserDetailsService`가 LOCAL·ACTIVE가 아닌 회원을 모두 `UsernameNotFoundException`으로 처리 → 항상 더미 해시 비교 경로로 들어감

### 3. 72바이트를 넘는 비밀번호로 로그인하면 500
- 원인: Spring Security 6.3+의 `BCryptPasswordEncoder`는 72바이트를 넘는 입력에 `IllegalArgumentException`을 던진다. `@Size`는 글자 수를 세므로 한글 25자(75바이트)를 통과시킨다
- 해결: `@MaxBytes(72)` 검증기를 만들어 가입·로그인 요청 모두에 적용. 계정 조회 전에 검사하므로 계정 존재 여부와 무관하게 같은 400

### 4. 수동 curl 테스트가 전부 415
- 증상: 앱 문제가 아니라 curl 명령 문제
- 원인: zsh는 따옴표 없는 변수(`$H`)를 공백으로 나누지 않아 헤더 여러 개가 하나의 잘못된 인자로 전달됨
- 해결: 헤더를 각각 `-H '...'`로 명시. README의 curl 예시도 같은 형식으로 작성

## 학습 내용
- **사용자 열거(User Enumeration) 방지**: 상태 코드·본문뿐 아니라 **응답 시간**도 같아야 한다. `DaoAuthenticationProvider`는 없는 사용자에도 더미 해시 비교를 해 시간을 맞춘다(Security 7.1.3 바이트코드에서 `mitigateAgainstTimingAttack` 확인). 단, 이 보호는 "없는 사용자" 경로에만 있으므로 다른 실패 사유도 그 경로로 모아야 한다
- **`hideUserNotFoundExceptions`**: 기본값 `true`. `UsernameNotFoundException`을 `BadCredentialsException`으로 바꿔 던진다
- **Security 7 변경**: `DaoAuthenticationProvider`의 기본 생성자가 없어지고 `UserDetailsService`를 생성자로 받는다
- **Boot 4 / Jackson 3**: 필터에서 JSON을 쓸 때 `tools.jackson.databind.json.JsonMapper`를 주입받는다. `@AutoConfigureMockMvc` 패키지는 `org.springframework.boot.webmvc.test.autoconfigure`로 바뀌었다
- **Hibernate enum 매핑**: MySQL 방언은 `@Enumerated(STRING)`을 MySQL `ENUM` 타입으로 매핑하려 해 VARCHAR 컬럼과 `validate`가 어긋날 수 있다 → `@JdbcTypeCode(SqlTypes.VARCHAR)`로 명시
- **중복 방지 2단계**: exists 조회는 빠른 거절용이고 정합성 보장은 DB UNIQUE 제약이 한다. `saveAndFlush`로 INSERT를 즉시 실행해 위반을 서비스 안에서 받는다
- **동시성 테스트**: 테스트에 `@Transactional`을 붙이면 커밋되지 않아 경쟁 상황을 재현할 수 없다. `CountDownLatch` 두 개(준비·출발)로 스레드를 동시에 출발시킨다
- **정규화 후 검증**: 레코드 compact 생성자에서 정규화하면 Bean Validation이 정규화된 값을 검사하므로, 검증·저장·조회가 같은 값을 본다
- **ERROR dispatch**: 예외가 `/error`로 전달될 때 원래 HTTP 메서드가 유지되므로, GET만 허용하는 체인에서는 `dispatcherTypeMatchers(ERROR, FORWARD)`를 따로 허용해야 한다

## 다음 Phase로 넘기는 사항
- **IP rate limit**(가입·`check-username`·로그인)은 Phase 4에서 Redis 기반으로 함께 구현(2026-11-27 결정)
- CSRF 방어(OriginCheckFilter)는 Phase 3. 화면 JS는 이미 `X-Requested-With`를 보내고 있음
- 로그인 응답에 Access Token 추가, `JwtAuthenticationFilter`, `/api/members/me`는 Phase 2
- 브라우저 수동 확인 결과는 사용자 확인 후 이 문서에 추가
- 수동 확인 중 로컬 DB(compose MySQL)에 `manual_*` 테스트 회원 1건이 남아 있음(테스트 DB와 무관)
