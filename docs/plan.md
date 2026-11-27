# Spring Boot 인증 토이 프로젝트 — 최종 개발 계획서 (v1.0)

> 작성일 2026-11-27 · 상태 **승인됨** (2026-11-27) · 확정 결정은 §8 참조
> 이전 버전: `auth-toy-plan.md`(v0.1) → 본 문서가 대체
> 검토: ECC `planner`, `architect`(1차), `security-reviewer`(1차·2차 — 개정 설계 재검토)
> 표기: ⚠️ 사용자 결정 필요 · 🔍 착수 시 공식 문서로 재확인 필요(불확실)

---

## 0. 프로젝트 목적과 범위

Spring Boot 입문자가 일반 로그인 → JWT → RTR → Redis 블랙리스트 → 네이버·카카오 OAuth2 를 **직접 구현**하며 인증·인가와 보안 설계 원리를 학습한다. 금융권 전산직 포트폴리오로서 **보안·동시성·데이터 정합성·장애 대응·테스트**를 증빙 가능한 형태(테스트 코드, 설계 결정 기록, Phase 로그)로 남긴다.

**범위 외**: 계정 연동(link), 이메일 소유 인증, 비밀번호 재설정/변경, 회원 탈퇴, 관리자, 다중 서버·Redis Cluster, CI/CD(선택).
→ 범위 외 항목이 없기 때문에 생기는 잔여 위험은 §12에 명시한다.

### MVP 마일스톤
| MVP | 완료 Phase | 시연 가능한 것 | Git 태그 |
|---|---|---|---|
| **MVP-1 기본 인증** | Phase 2 | 가입 → 로그인 → AT로 보호 API 접근, 만료·위조 토큰 거부 | `mvp-1` |
| **MVP-2 토큰 보안** | Phase 4 | RTR, 재사용 탐지, 패밀리 단위 AT·RT 즉시 무효화, 로그아웃, 로그인 rate limit, Redis 장애 fail-closed | `mvp-2` |
| **MVP-3 소셜 통합** | Phase 5 | 네이버·카카오 로그인 후 동일 JWT 체계 | `mvp-3` |
| (마무리) | Phase 6 | 보안 헤더, 로그 위생, README·설계 결정 기록 | `v1.0` |

---

## 1. 기술 스택·버전·호환성

### ⚠️ 결정 1 — Spring Boot 버전 (최초 요구사항은 "3.x")
| | 안 A: 요구사항 유지 | **안 B: 권장** |
|---|---|---|
| Boot | 3.5.16 (3.x 마지막 OSS 릴리스) | **4.1.x 최신 패치** (4.2.0은 갓 출시 → 2주 이상 지난 패치 대기) |
| Java | 21 LTS | **25 LTS** (21도 가능) |
| Security | 6.5 | 7.x |
| Gradle | 8.14.x | 9.x (Boot 4 요구 버전 🔍) |
| 지원 | **OSS 지원 2026-06-30 종료** — 이후 보안 패치 없음 | OSS 지원 중 |
| 단점 | 금융권 포트폴리오에서 "EOL 프레임워크로 보안 프로젝트"는 감점 요인 | 입문 자료가 3.x보다 적음, Jackson 3 기본·모듈화 starter |

**권장 이유**: 이 프로젝트의 핵심 메시지가 "보안"이므로 지원 종료 버전은 설계 의도와 충돌한다. 본 계획의 코드 설계(Lambda DSL, `OncePerRequestFilter`, `OAuth2UserService`, `@ConfigurationProperties`)는 두 버전 모두에서 동작하는 API만 쓴다.

### 공통 스택
| 구성 | 선택 | 이유 / 호환성 메모 |
|---|---|---|
| JDK 설치 | 로컬 JDK 27(비LTS)과 별도로 LTS 설치, Gradle Toolchain 고정 | 비LTS는 Gradle·Boot 지원 보장 없음 |
| JWT | **jjwt** `jjwt-api` + `jjwt-impl` + JSON 모듈 | 커스텀 필터 학습에 직관적. **안 B에서는 `jjwt-gson` 사용 권장** — `jjwt-jackson`은 Jackson 2 기반이고 Boot 4는 Jackson 3 기본·Jackson 2 지원 deprecated. 🔍 jjwt 최신 버전과 Jackson 3 지원 여부는 P0에서 GitHub releases로 확인 |
| DB | MySQL **8.4 LTS** | 8.0은 2026-04 EOL |
| 마이그레이션 | Flyway + `flyway-mysql`(Flyway 10+ 필수 모듈), 안 B는 `spring-boot-starter-flyway` 필요 | `ddl-auto: validate`와 조합 |
| Cache | Redis **7.4** 단일 노드, AOF `everysec`, `maxmemory 256mb`, `maxmemory-policy noeviction` | Cluster 미사용 전제(멀티키 Lua의 CROSSSLOT 문제 회피) |
| 테스트 | JUnit 5, MockMvc, spring-security-test, Testcontainers(`@ServiceConnection`) | `@MockBean` 대신 `@MockitoBean`. 🔍 Boot 4 관리 Testcontainers 2.x는 모듈 이름이 바뀌었을 수 있음 → Initializr 생성 결과 기준 |
| 프런트 | static HTML/CSS/Vanilla JS, 외부 CDN 금지 | CSP `script-src 'self'` 유지 |
| 인프라 | Docker Compose(mysql, redis) | **Docker 미설치 → P0 선행** |

---

## 2. 핵심 설계 명세 (Phase에서 참조)

### 2.1 JWT 명세 (요구 10)
| 항목 | Access Token | Refresh Token |
|---|---|---|
| 알고리즘 | HS256 | HS256 |
| 서명 키 | `JWT_ACCESS_SECRET` (≥256bit, Base64) | `JWT_REFRESH_SECRET` (**별도 키**) |
| 헤더 `typ` | `at+jwt` (RFC 9068 형식) | `rt+jwt` |
| `iss` | `auth-toy` | `auth-toy` |
| `aud` | `auth-toy-api` | `auth-toy-reissue` |
| `sub` | memberId(문자열) | memberId |
| `jti` | UUID | UUID |
| `fid` | familyId (**요구 1**) | familyId |
| `iat`, `exp` | exp = min(now+15m, family absExp) | exp = family absExp (로그인 + 7일, 절대 만료) |
| 기타 | `role` | - |
| 금지 | 이메일·닉네임 등 PII | 동일 |

**검증 순서** (`JwtProvider.parseAccess/parseRefresh`)
1. 토큰 길이 상한(예: 4KB) 초과 거부
2. 서명 검증 — 용도별 키 하나로만 `verifyWith`. 서명 없는 토큰(`alg:none`)은 jjwt가 기본 거부, 헤더 `alg`가 `HS256`이 아니면 명시 거부
3. 헤더 `typ` 일치 (AT 자리에 RT → 키도 typ도 달라 이중 거부)
4. `iss`, `aud` 일치 (`requireIssuer`, `requireAudience`)
5. 필수 클레임 존재: `sub, jti, fid, iat, exp` (+AT는 `role`)
6. `exp` 검증 — **허용 시계 오차 0초** (단일 서버, 같은 시계). 0이 아니게 바꾸면 블랙리스트 TTL에도 같은 값을 더해야 함(2차 검토 지적)
7. 실패 유형 → `ErrorCode`: `TOKEN_EXPIRED` / `TOKEN_INVALID`(서명·형식·typ·iss·aud·클레임 누락 모두 동일 코드로 응답, 서버 로그에만 상세 사유)

**키 관리**: 키가 32바이트 미만이거나 비어 있으면 **기동 실패**(`@Validated`). 키는 `openssl rand -base64 48`로 생성. 키 교체 시 전체 재로그인을 수용(kid 기반 로테이션은 향후 과제).

### 2.2 Redis 키 구조·상태·TTL (요구 9)
> 아래 `{}`는 표기일 뿐 실제 키에 중괄호를 쓰지 않는다(Cluster 해시태그 오해 방지). Redis에는 **RT 원문을 저장하지 않고 jti만** 키로 쓴다.

| 키 | 타입 | 필드 / 값 | 상태값 | TTL |
|---|---|---|---|---|
| `auth:fam:<fid>` | Hash | `mid, st, cur(현재 RT jti), lt(loginType), absExp, reason, revokedAt` | `ACTIVE` → `REVOKED` | **`PEXPIREAT absExp`** (절대 시각. 회전·폐기 시 TTL을 다시 걸지 않음 → 세션 연장 우회 차단) |
| `auth:rt:<jti>` | Hash | `mid, fid, st, usedAt, next(교체된 새 jti)` | `ACTIVE` → `USED` | `PEXPIREAT` RT exp (= absExp) |
| `auth:bl:at:<jti>` | String | `LOGOUT` | - | AT exp − now (+ 허용 오차, 현재 0) |
| `auth:rl:login:ipuser:<ip>:<sha256(username)>` | String(카운터) | 실패 횟수 | - | 15분 |
| `auth:rl:login:user:<sha256(username)>` | String | 실패 횟수 | - | 1시간 |
| `auth:rl:ip:<scope>:<ip>` | String | 요청 횟수 (scope = login, signup, oauth) | - | 1분 |

**사용된 RT 기록 보존 기간 (요구 3)**: `auth:rt:<jti>`는 `USED`가 된 뒤에도 **그 RT의 원래 만료 시각(= 패밀리 absExp)까지** 보존한다. 만료 후에는 JWT `exp` 검증에서 먼저 거부되므로 기록이 필요 없다.

**값 예시**
```
HGETALL auth:fam:f-3b1c…   → mid=42 st=ACTIVE cur=9b2d… lt=LOCAL absExp=1764835200000
HGETALL auth:rt:7a10…      → mid=42 fid=f-3b1c… st=USED usedAt=1764231300000 next=9b2d…
HGETALL auth:rt:9b2d…      → mid=42 fid=f-3b1c… st=ACTIVE
GET     auth:bl:at:c44e…   → "LOGOUT"   (TTL 512)
```

**데이터 유실 정책 (fail-closed)**
| 상황 | 결과 | 이유 |
|---|---|---|
| `auth:fam` 없음 (만료·flush·재시작 유실) | 해당 AT·RT 모두 **무효(401)** → 재로그인 | 상태를 확인할 수 없으면 허용하지 않는다 |
| `auth:rt` 없음 | reissue 401 `RT_INVALID` | 동일 |
| rate limit 키 유실 | 카운터 초기화 | 보안 약화가 일시적·제한적이라 수용 |
| AOF everysec 크래시 | 최대 1초분의 `REVOKED` 기록 유실 가능 → 폐기된 패밀리 부활 가능 | **잔여 위험으로 문서화** (토이 범위에서 수용) |
| 메모리 상한 도달(noeviction) | 쓰기 실패 → 503 | 조용한 키 삭제(eviction)보다 명시적 실패가 안전. 키 수·메모리 모니터링 명령을 README에 기재 |

### 2.3 패밀리 단위 무효화 (요구 1·2)
- AT·RT 모두 `fid`를 가진다. **JWT 필터는 매 요청** `auth:fam:<fid>` 상태와 `auth:bl:at:<jti>` 존재 여부를 **Lua 1회 호출**(`access_check.lua`)로 확인한다.
  - 반환 `VALID` → 인증 성공 / `REVOKED`·`FAMILY_MISSING`·`BLACKLISTED` → 401 `TOKEN_REVOKED`
- **로그아웃**: `fam.st=REVOKED(reason=LOGOUT)` + 현재 RT 키 삭제 + 제시된 AT jti를 `bl:at` 등록(이중 방어) → 그 패밀리에서 발급된 **모든 AT·RT가 즉시 401**.
- **재사용 탐지**: `fam.st=REVOKED(reason=REUSE_DETECTED)` → 공격자·정상 사용자가 가진 모든 AT·RT 즉시 401.
- 트레이드오프: 매 요청 Redis 조회 1회 → JWT의 stateless 이점 일부 포기. **즉시 차단을 위해 의도적으로 선택**(README 설계 결정에 기록).

### 2.4 RTR 동시성 정책 (요구 3)

**설정**: `app.jwt.reuse-grace-period: 3s` (요구 범위 2~3초 중 상한. 2차 검토는 5초를 권했으나 요구사항을 따르고, 느린 회선 오탐이 관찰되면 설정값만 조정)

**`reissue.lua` — 원자성**
- Redis는 Lua 스크립트를 **단일 스레드에서 끝까지 실행**하므로 그 사이에 다른 명령이 끼어들 수 없다 → 같은 RT로 동시에 온 요청 중 **정확히 하나만 `OK`**.
- 단, 스크립트 도중 오류가 나도 **이미 수행된 쓰기는 롤백되지 않는다** → 모든 검증(읽기)을 먼저 하고 쓰기는 마지막에 몰아서 한다.
- 사용 키는 전부 `KEYS`로 전달(old rt, fam, new rt). `now`는 앱의 `Clock`에서 ARGV로 전달(테스트에서 시간 제어 가능). 앱과 Redis 시계는 NTP 동기 전제(TTL은 Redis 시계 기준).

| 반환값 | 조건 | 서버 처리 | HTTP | 쿠키 | 클라이언트 처리 |
|---|---|---|---|---|---|
| `OK` | rt ACTIVE, fam ACTIVE, `fam.cur == jti` | old → USED(usedAt, next), new ACTIVE, `fam.cur=new` | 200 + 새 AT | 새 RT 설정 | AT 메모리 저장 |
| `GRACE` | rt USED, `now − usedAt ≤ grace` | 아무것도 쓰지 않음, 패밀리 유지 | **409** `RT_CONCURRENT_REFRESH` | 변경 없음 | 300ms 후 **1회만** 재시도. 409를 로그아웃으로 처리하지 않음 |
| `REUSE_DETECTED` | rt USED, `now − usedAt > grace` | **fam REVOKED** (reason=REUSE_DETECTED), WARN 보안 로그(mid, fid, jti만) | 401 `RT_REUSE_DETECTED` | 삭제 | 로그인 화면 |
| `REVOKED` | fam 없음 또는 REVOKED | 없음 | 401 `RT_REVOKED` | 삭제 | 로그인 화면 |
| `NOT_FOUND` | rt 키 없음 | 없음 | 401 `RT_INVALID` | 삭제 | 로그인 화면 |
| `INTEGRITY_VIOLATION` | rt의 mid·fid가 JWT 클레임과 불일치, 또는 ACTIVE인데 `fam.cur ≠ jti` | **fam REVOKED** (reason=INTEGRITY), ERROR 로그 | 401 `RT_INVALID` | 삭제 | 로그인 화면 |
| `SESSION_ENDING` | absExp − now < 60초 | 재발급하지 않음 | 401 `SESSION_EXPIRED` | 삭제 | 재로그인 안내(수 초짜리 AT 재발급 루프 방지) |

※ JWT 서명·만료·typ 검증 실패는 Lua 이전에 401 `RT_INVALID`.
※ Redis 예외 → 503 (§2.9).

**동일 탭 vs 서로 다른 탭**
| 상황 | 원인 | 대응 | 서버에 중복 요청 도달? |
|---|---|---|---|
| 동일 탭 | 여러 API가 동시에 401 → 각자 reissue | `api.js` **Promise single-flight**: 진행 중인 reissue Promise를 공유 | 아니오 |
| 서로 다른 탭 | 탭마다 JS 메모리가 분리 → single-flight 불가 | **Web Locks API** `navigator.locks.request('auth-reissue', …)`로 탭 간 직렬화. 두 번째 탭은 첫 탭이 받은 **새 RT 쿠키**(쿠키는 탭 간 공유)로 요청 → 정상 `OK` | 거의 없음 |
| Web Locks 미지원 | secure context가 아닌 환경(http + 비localhost) | single-flight만 사용, 서버 `GRACE`(409)가 안전망 | 가능 → 409 → 재시도 |
| 응답 유실 | 서버는 회전했는데 브라우저가 응답·쿠키를 못 받음(탭 종료, 네트워크 단절, Redis 응답 타임아웃) | 구 RT 재전송 → grace 이내면 409, 이후면 REUSE → **정상 사용자가 로그아웃됨** | **잔여 위험(문서화)**. 새 토큰을 다시 돌려주려면 새 RT 원문 저장이 필요해 요구 9와 충돌하므로 채택하지 않음 |

### 2.5 SecurityFilterChain 분리 (요구 4)

```mermaid
flowchart TD
  REQ[요청] --> M1{"@Order(1) oauth2Chain<br/>/oauth2/authorization/**<br/>/login/oauth2/code/**"}
  M1 -- 일치 --> O[OAuth2 로그인 필터<br/>임시 세션: 인가요청(state)만 보관]
  M1 -- 불일치 --> M2{"@Order(2) apiChain<br/>/api/**"}
  M2 -- 일치 --> A1[OriginCheckFilter] --> A2[JwtAuthenticationFilter] --> A3[Controller]
  M2 -- 불일치 --> M3["@Order(3) webChain<br/>정적 리소스 허용 목록 GET만"]
  M3 --> W[permitAll 또는 denyAll]
```

| 항목 | oauth2Chain | apiChain | webChain |
|---|---|---|---|
| 매칭 | `/oauth2/authorization/**`, `/login/oauth2/code/**` | `/api/**` | 그 외 전부 |
| 세션 | `STATELESS`(SecurityContext 세션 미저장). 세션은 `HttpSessionOAuth2AuthorizationRequestRepository`가 **state 보관 시에만** 생성 | `STATELESS` | `STATELESS` |
| RequestCache | 비활성 | 비활성 | 비활성 |
| CSRF(Spring) | 기본 유지(GET만 오므로 영향 없음) | **비활성** → OriginCheckFilter로 대체 | 비활성(GET만 허용) |
| 인증 | `oauth2Login` + `userService` + **successHandler·failureHandler 명시**, `loginPage("/login.html")`로 기본 로그인 페이지 생성 방지 | JWT 필터, JSON 401/403 | 없음 |
| 기타 | 세션 타임아웃 5분, 핸들러에서 `session.invalidate()` + JSESSIONID 만료 쿠키 전송, `/oauth2/authorization/**` IP rate limit | `formLogin`·`httpBasic`·기본 `logout` 비활성 | - |

**정적 리소스 접근 정책 (webChain)**
- 허용(GET·HEAD만): `/`(→ `/login.html` 리다이렉트), `/login.html`, `/signup.html`, `/success.html`, `/fail.html`, `/css/**`, `/js/**`, `/favicon.ico`, `/error`
- 그 외 경로·메서드: `denyAll`
- `success.html`이 공개여도 되는 이유: 페이지 자체에는 데이터가 없고, 사용자 정보는 AT가 있어야 받는 API로만 조회한다.

🔍 `STATELESS` 정책에서 OAuth state 세션 저장이 정상 동작하는지는 Security 버전별로 P5에서 테스트로 실측한다(성공 콜백 + state 불일치 + 세션에 `SPRING_SECURITY_CONTEXT`가 없는지 확인). 안 되면 `IF_REQUIRED` + `NullSecurityContextRepository`로 전환한다.

**JSESSIONID 쿠키**: `HttpOnly`, **`SameSite=Lax`**(OAuth 콜백은 외부 사이트에서 온 top-level GET → Strict면 세션 쿠키가 안 붙어 state를 못 찾음), prod는 `Secure`.

### 2.6 CSRF 방어와 OriginCheckFilter (요구 5)
- **적용 범위**: apiChain 내 `/api/**`의 **POST·PUT·PATCH·DELETE 전부** (login, signup, reissue, logout 포함). 규칙을 단순하게 유지하기 위해 Bearer 전용 API도 포함한다.
- **미적용**: oauth2Chain 전체(인가 시작·**콜백** — state 파라미터로 CSRF 방어), webChain(GET만), `/api/**`의 GET(규칙: **GET은 상태를 바꾸지 않는다**).
- **검사 내용**
  1. `Origin` 헤더 **필수**, 허용 목록과 **정확 일치**(스킴+호스트+포트). 없음·`null`·불일치 → 403 `CSRF_REJECTED`
  2. `X-Requested-With: XMLHttpRequest` 필수 → cross-origin이면 CORS preflight가 발생하는데 CORS를 허용하지 않으므로 차단
- **필터 순서**: OriginCheckFilter → JwtAuthenticationFilter (위조 요청이 Redis 부하를 만들지 못하게).
- **CORS**: 설정하지 않음(동일 오리진 전용).
- **쿠키**: RT `HttpOnly; Secure; SameSite=Lax; Path=/api/auth; Max-Age=absExp−now`.
- **왜 Spring CsrfTokenRepository가 아닌가**: 토큰 쿠키를 JS가 읽어 헤더로 복사하는 구성이 필요해 정적 페이지에서 복잡해지고, SameSite=Lax + Origin 정확 일치 + 커스텀 헤더 조합이 같은 공격(cross-site 요청 위조, 로그인 CSRF)을 막는다. 서브도메인 같은 same-site 요청은 SameSite로 막히지 않으므로 **Origin 검사가 핵심 방어선**이다.
- curl 테스트 시 `-H 'Origin: http://localhost:8080' -H 'X-Requested-With: XMLHttpRequest'` 필요(README 기재).

### 2.7 회원·소셜 이메일 정책 (요구 6)
**테이블** (단일 `member`, Flyway `V1__create_member.sql`)

| 컬럼 | 타입 | 제약 | LOCAL | NAVER/KAKAO |
|---|---|---|---|---|
| id | BIGINT | PK | ✓ | ✓ |
| username | VARCHAR(20) | UNIQUE, NULL | 필수(소문자·숫자·`_`, 4~20자로 정규화) | **NULL** |
| password | VARCHAR(255) | NULL | BCrypt | **NULL** |
| email | VARCHAR(255) | **UNIQUE**, NULL | 필수(소문자 정규화) | **NULL** (사용 안 함) |
| provider | VARCHAR(10) | NULL | NULL | NAVER/KAKAO |
| provider_id | VARCHAR(100) | UNIQUE(provider, provider_id) | NULL | 필수 |
| provider_email | VARCHAR(255) | **비고유**, NULL | NULL | Provider가 준 경우만(표시용) |
| nickname | VARCHAR(50) | NULL | 선택 | Provider 값, 없으면 `네이버사용자`/`카카오사용자` |
| login_type | VARCHAR(10) | NOT NULL | LOCAL | NAVER/KAKAO |
| role, status, created_at, updated_at | | | | |

**정책**
1. 소셜 회원 식별은 **(provider, provider_id)만** 사용한다.
2. `email`(UNIQUE)은 LOCAL 회원 전용. 소셜 이메일은 `provider_email`에만 저장하며 **인증·조회·중복검사에 절대 사용하지 않는다**.
3. 같은 이메일의 LOCAL 계정이 있어도 **별도 소셜 계정**을 만든다. 충돌 사실은 사용자에게 알리지 않는다(존재 노출 방지). success.html의 "로그인 방식"으로 어떤 계정인지 구분된다.
4. 이메일 미제공(카카오 비즈앱 아님, 동의 거부) → `provider_email = NULL`로 정상 가입.
5. 소셜 회원은 username·password가 없으므로 일반 로그인 시 "없는 계정"과 **동일 응답 + 더미 BCrypt 비교**.
6. LOCAL 이메일은 **소유권 미검증** 값임을 요구사항에 명문화 → 향후 비밀번호 재설정·연동에서 신뢰 근거로 쓰지 않는다.
7. Provider 닉네임은 길이 제한·제어문자 제거 후 저장, 화면 출력은 `textContent`만(저장형 XSS 방지).
8. 계정 연동은 범위 외. 추가 시 "로그인 상태 + 재인증 후 명시적 연동"만 허용(README 향후 과제).

### 2.8 프런트 토큰 보관과 success.html (요구 7·8)
**저장 규칙**: AT는 `api.js` 모듈 스코프 변수에만. RT는 HttpOnly 쿠키에만. `localStorage`·`sessionStorage`·IndexedDB·URL(쿼리·해시)·`console.log`에 토큰을 두지 않는다. CSP로 인라인·외부 스크립트 차단.

**문제 검토**: 페이지를 이동하면 JS 메모리가 초기화되어 AT가 사라진다. storage·URL 사용이 금지되므로 **이동한 페이지에서 AT를 다시 얻는 유일한 방법은 RT로 재발급**하는 것이고, 재발급하면 RTR 규칙상 RT가 회전한다.

| 대안 | 평가 |
|---|---|
| sessionStorage로 AT 전달 | 요구 7 위반 → 기각 |
| 로그인 응답 AT를 success.html에서 재사용 | 문서가 바뀌면 메모리가 사라지므로 **불가능** (2차 검토의 "일반 로그인은 reissue 불필요" 제안은 이 이유로 기각) |
| login과 success를 한 문서로 합치기 | 화면 명세(별도 HTML) 위반 → 기각 |
| RT를 회전시키지 않는 AT 발급 엔드포인트 | RTR·재사용 탐지 의미가 약해짐 → 기각 |
| **success.html 로드 시 reissue 1회 (채택)** | 로그인 직후 발급된 RT가 수 초 만에 회전되는 비용(Redis 연산 몇 번)을 수용 |

**불필요한 회전 최소화 규칙**
1. success.html은 **로드 시 정확히 1회** reissue (single-flight + Web Locks).
2. 이후 재발급은 **API가 401(`TOKEN_EXPIRED`)일 때만**. 주기적·선제 재발급 없음.
3. 뒤로가기 캐시(bfcache) 복원(`pageshow` 이벤트 `persisted=true`) 시 메모리 AT가 남아 있고 만료 전이면 reissue 생략.
4. 프리렌더링 중(`document.prerendering`)에는 실행하지 않고 활성화(`prerenderingchange`) 후 실행.
5. login.html은 로그인 성공 시 AT를 보관하지 않고 `location.replace('/success.html')`. login 응답 본문의 AT는 curl·API 테스트 용도로 유지.

### 2.9 Redis 장애 처리 (요구 14)
- **예외 변환 한곳**: `RedisAccess`류 Store 클래스(RefreshTokenStore, AccessTokenStateStore, LoginRateLimiter)에서 `RedisConnectionFailureException`, `QueryTimeoutException`, `RedisSystemException`을 잡아 `AuthStoreUnavailableException`(ErrorCode `AUTH_STORE_UNAVAILABLE`, 503)으로 변환.
- **필터에서 발생**: `@RestControllerAdvice`가 필터 예외를 잡지 못하므로 JwtAuthenticationFilter가 **직접 503 JSON을 쓰고 체인을 진행하지 않는다**. 익명으로 통과시키지 않는다.
- **컨트롤러·서비스에서 발생**: `GlobalExceptionHandler` → 503.
- **OAuth 성공 핸들러에서 발생**: 브라우저 리다이렉트 흐름이므로 `/fail.html?error=SERVICE_UNAVAILABLE`.
- **로그아웃 중 장애**: **503, 쿠키를 지우지 않는다**. 화면에 "로그아웃 처리에 실패했습니다. 잠시 후 다시 시도하세요" + 재시도 버튼. (쿠키를 지우면 사용자는 로그아웃됐다고 믿지만 서버 패밀리는 ACTIVE로 남는다. Redis가 죽어 있는 동안에는 AT 검증·reissue도 모두 503이므로 남은 쿠키로 접근할 수 없다.)
- 클라이언트는 503에서 토큰을 버리지 않고 안내 후 재시도한다(401과 구분).
- 타임아웃: Lettuce command 2s, connect 1s. (너무 짧으면 "서버는 회전했는데 앱은 타임아웃" 오탐이 늘어남 — §2.4 응답 유실)
- 정적 페이지·회원가입 본 처리(DB)는 Redis와 무관하게 동작. 단, signup IP rate limit은 Redis를 쓰므로 장애 시 503.

### 2.10 로그인 rate limit (요구 12 — 필수)
| 키 | 기준 | 임계치 | 초과 시 |
|---|---|---|---|
| `rl:ip:login:<ip>` | IP별 시도(성공·실패) | 20회/1분 | 429 |
| `rl:login:ipuser:<ip>:<h(username)>` | IP+아이디 실패 | 5회/15분 | 429 |
| `rl:login:user:<h(username)>` | 아이디 전체 실패 | 50회/1시간 | 429 |
| `rl:ip:signup:<ip>` | 가입·아이디 중복확인 | 10회/1분 | 429 |
| `rl:ip:oauth:<ip>` | `/oauth2/authorization/**` | 10회/1분 | 429(세션 폭증 DoS 방지) |

- **계정 잠금 DoS 대응**: 피해자 아이디로 실패를 쌓아 피해자를 잠그는 공격을 막기 위해 짧은 잠금은 **IP+아이디** 조합에만 걸고, 아이디 전체 기준은 높은 임계치로 둔다(2차 검토 반영). 영구 잠금 없음.
- **열거 방지**: 존재하지 않는 아이디도 동일하게 카운트, 응답 메시지·`Retry-After` 값 동일.
- **원자성**: `rate_limit.lua` — `INCR` 후 값이 1이면 `PEXPIRE`(TTL 없는 영구 키 방지).
- **정규화**: username은 trim + 소문자로 DB 비교 규칙과 동일하게 정규화 후 SHA-256(로그·Redis에 원문 미저장).
- **순서**: IP 제한 검사 → (통과 시) BCrypt 비교 → 실패면 카운터 증가, 성공이면 IP+아이디 카운터 삭제. (IP 제한을 먼저 해야 BCrypt CPU 소모 공격을 막음)
- **IP 판별**: `request.getRemoteAddr()`. 프록시 뒤 운영은 `server.forward-headers-strategy=framework` + 신뢰 프록시 설정(README).
- **Redis 장애**: 503 (fail-closed 일관).
- **응답**: login 실패는 `fail.html?error=LOGIN_FAILED`, 429는 `fail.html?error=TOO_MANY_ATTEMPTS`.

### 2.11 응답 캐시·헤더·로그 (요구 11 및 공통)
- `login`, `reissue`, `logout`, `/api/members/me`, OAuth 성공 리다이렉트 응답: `Cache-Control: no-store` + `Pragma: no-cache`.
- 전역 헤더(Phase 6): CSP `default-src 'self'; script-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: same-origin`, prod HSTS.
- 로그: 토큰·비밀번호·`code`·`state`·Authorization 헤더·쿠키 금지. 식별자는 `mid`, `fid`, `jti`만. username은 해시 또는 제어문자 제거 후 마스킹. `server.error.include-stacktrace=never`, `include-message=never`.

### 2.12 설정·비밀정보 (요구 13)
- `spring.jpa.hibernate.ddl-auto: validate`, `open-in-view: false`. 스키마 변경은 **오직 Flyway 마이그레이션 파일**로.
- `.env`, `application-prod.yml`의 실제 값, `*.pem`, `*.key`는 `.gitignore`. 커밋하는 것은 `.env.example`과 `${ENV}` 참조만 있는 yml.
- 기동 시 검증: JWT 키 길이, `prod` 프로파일에서 `cookie.secure=false`면 기동 실패.
- Phase 종료 커밋 전 `git diff --cached`로 비밀값 수동 점검(체크리스트 항목). 자동 스캐너(gitleaks 등)는 선택.

---

## 3. Phase별 계획

공통 규칙 — **모든 Phase 종료 시**
1. `./gradlew clean test` 전체 통과
2. Conventional Commits로 커밋(예: `feat(auth): add refresh token rotation`), MVP Phase는 태그
3. `docs/devlog/phase-N.md` 작성: 커밋 해시 · 테스트 결과 요약(통과 수, 핵심 시나리오) · 트러블슈팅(증상 → 원인 → 해결) · 학습 내용 · 다음 Phase로 넘기는 이슈
4. 설계 결정이 생기면 README "설계 결정 기록"에 추가(결정 / 대안 / 선택 이유 / 잔여 위험)

---

### Phase 0. 환경 구성 — 3~6h · Low
**목표**: 빈 앱이 MySQL·Redis에 연결되어 기동되고 테스트 기반이 준비된다.
**선행 조건**: ⚠️ 결정 1(Boot 버전) 확정

**체크리스트**
- [ ] JDK LTS 설치, `JAVA_HOME` 설정 / Docker 런타임 설치
- [ ] Initializr로 생성(Web, Security, OAuth2 Client, JPA, Validation, MySQL, Data Redis, Flyway, Testcontainers)
- [ ] 버전 호환 확인 🔍: jjwt 최신 릴리스·JSON 모듈, Flyway starter, Testcontainers 모듈명 → `docs/devlog/phase-0.md`에 기록
- [ ] `docker-compose.yml`: `mysql:8.4`, `redis:7.4-alpine`(`--requirepass`, `--appendonly yes`, `--maxmemory 256mb`, `--maxmemory-policy noeviction`), 포트 `127.0.0.1` 바인딩, healthcheck
- [ ] `.gitignore`, `.env.example`, `application.yml` / `-local.yml` / `-prod.yml`(값은 `${ENV}`만)
- [ ] `V1__create_member.sql`(§2.7), `ddl-auto: validate`
- [ ] `IntegrationTestSupport`(Testcontainers MySQL·Redis, `@ServiceConnection`)
- [ ] 네이버·카카오 콘솔 등록 **시작**(§4)

**구현 파일**: `build.gradle`, `settings.gradle`, `docker-compose.yml`, `.env.example`, `.gitignore`, `src/main/resources/application*.yml`, `db/migration/V1__create_member.sql`, `AuthApplication.java`, `test/.../support/IntegrationTestSupport.java`, `AuthApplicationTests.java`
**테스트**: contextLoads(Testcontainers), Flyway 적용 후 `validate` 통과
**완료 기준**: `docker compose up -d` → `./gradlew test` 통과, 엔티티 없이도 Flyway 테이블 생성 확인(`flyway_schema_history`)
**기록**: devlog-0 (버전 확인 결과 포함)

---

### Phase 1. 일반 회원가입·로그인 — 7~11h · Medium
**목표**: 가입하고 아이디·비밀번호 인증이 된다(토큰 없음).
**선행 조건**: P0

**체크리스트**
- [ ] `Member` 엔티티(정적 팩토리 `createLocal`, `createSocial`로 §2.7 일관성 보장), enum `Role`, `LoginType`, `Provider`, `MemberStatus`
- [ ] `MemberRepository`: `findByUsername`, `existsByUsername`, `existsByEmail`, `findByProviderAndProviderId`
- [ ] `SignupRequest` 검증: username 정규화·패턴, 이메일 형식, 비밀번호 8자 이상·72바이트 이하
- [ ] `MemberService.signup`: 중복 검사 + DB UNIQUE 위반(`DataIntegrityViolationException`) → 409
- [ ] `ErrorCode`, `BusinessException`, `ErrorResponse`, `GlobalExceptionHandler`
- [ ] `CustomUserDetailsService`(username 조회, LOCAL만), `DaoAuthenticationProvider`(존재하지 않는 사용자에 대한 타이밍 보호 내장 🔍 동작 확인)
- [ ] `SecurityConfig` 1차: 3개 체인 골격(§2.5) 중 apiChain·webChain, `PasswordEncoder`, `AuthenticationManager`
- [ ] `AuthController`: `POST /api/auth/signup`, `POST /api/auth/login`(이 단계는 200 `{memberId}`만)
- [ ] `GET /api/members/check-username`
- [ ] `login.html`, `signup.html`, `css/style.css`, `js/login.js`, `js/signup.js`
- [ ] 로그인 실패 → `fail.html?error=LOGIN_FAILED`, `fail.html`·`js/fail.js`(오류 코드 허용 목록 매핑, `textContent`)

**구현 파일**: `member/entity/*`, `member/repository/MemberRepository`, `member/service/MemberService`, `member/dto/SignupRequest`, `member/controller/MemberController`(check-username), `auth/controller/AuthController`, `auth/dto/LoginRequest`, `global/security/CustomUserDetailsService`, `global/config/SecurityConfig`, `global/exception/*`, `static/*`
**테스트 (자동)**
- 정상 가입 201 / BCrypt 해시 저장(`$2a$` 또는 `$2b$`, 원문과 다름)
- 아이디 중복·이메일 중복 409 / **동시 가입 2건 → 1건만 성공**(UNIQUE, 2스레드)
- 정상 로그인 200 / 틀린 비밀번호·없는 아이디·소셜 회원 username 시도 → **동일 401 응답**
- 검증 실패 400(필드 오류 포맷)
**수동**: 브라우저 signup → login → 실패 시 fail.html
**완료 기준**: 위 테스트 통과, 실패 응답이 계정 존재 여부와 무관하게 동일
**⚠️ 결정 5**: 가입 중복 응답을 필드별(`USERNAME_DUPLICATED`/`EMAIL_DUPLICATED`)로 줄지, 단일 메시지로 줄지

---

### Phase 2. JWT Access Token — 8~12h · Medium → **MVP-1**
**목표**: 로그인 시 AT를 발급하고, AT만으로 보호 API에 접근한다.
**선행 조건**: P1

**체크리스트**
- [ ] `JwtProperties`(`@ConfigurationProperties("app.jwt")` + `@Validated`, `Duration` 15m/7d, 키 길이 검증)
- [ ] `JwtProvider`: §2.1 발급·검증 전체(AT 부분), `Clock` 주입
  - 이 단계에서 `fid`는 로그인 시 생성한 UUID를 넣되 Redis 확인은 P4에서 활성화
- [ ] `JwtAuthenticationFilter`(`OncePerRequestFilter`, **빈 자동등록 금지**, `shouldNotFilter`: signup·login·reissue·logout)
  - 토큰 없음 → 통과(익명) / 검증 실패 → SecurityContext 비우고 EntryPoint가 401
- [ ] `JsonAuthenticationEntryPoint`(401), `JsonAccessDeniedHandler`(403), 필터용 `ErrorResponseWriter`
- [ ] `MemberController` `GET /api/members/me`(`MemberResponse`: id, username, nickname, loginType), `GET /api/test/protected`
- [ ] login 응답 `{accessToken, expiresIn}` + `Cache-Control: no-store`

**구현 파일**: `global/config/JwtProperties`, `global/jwt/JwtProvider`, `global/jwt/JwtAuthenticationFilter`, `global/jwt/TokenType`, `global/security/JsonAuthenticationEntryPoint`, `JsonAccessDeniedHandler`, `ErrorResponseWriter`, `member/dto/MemberResponse`, `test/TestController`(또는 `ProtectedController`)
**테스트 (자동)**
- `JwtProviderTest`(단위): 정상 / 만료(고정 Clock) / 다른 키 서명 / payload 변조 / `alg:none` / typ 불일치 / iss·aud 불일치 / 필수 클레임 누락 / RT를 AT로 사용 → 각각 기대 예외
- MockMvc: 토큰 없음 401, 정상 200, 만료 401 `TOKEN_EXPIRED`, 위조 401 `TOKEN_INVALID`, login 응답 헤더 `no-store`
- 키 32바이트 미만이면 컨텍스트 기동 실패
**수동**: `curl` 로그인 → Bearer로 me
**완료 기준**: AT로 me 200, 위 모든 비정상 토큰 401 JSON → **태그 `mvp-1`**

---

### Phase 3. Refresh Token + RTR + CSRF 방어 — 12~18h · High
**목표**: RT 쿠키로 재발급하고, 동시성·재사용을 §2.4 정책대로 처리한다.
**선행 조건**: P2

**체크리스트**
- [ ] RT 발급(§2.1, 별도 키, `rt+jwt`, `aud=auth-toy-reissue`)
- [ ] `CookieProperties` + `ResponseCookie`로 RT 쿠키(§2.6), 삭제 쿠키는 **같은 Path·속성 + Max-Age=0**
- [ ] `RedisConfig`(Lettuce 타임아웃, `DefaultRedisScript` 빈 3개 로드)
- [ ] `redis/create_family.lua`: fam + 첫 rt 생성, `PEXPIREAT absExp`
- [ ] `redis/reissue.lua`: §2.4 반환값 7종, 읽기→검증→쓰기 순서, `PEXPIREAT`
- [ ] `RefreshTokenStore`: createFamily / rotate / revokeFamily, Redis 예외 → `AuthStoreUnavailableException`
- [ ] `TokenService`: 로그인 시 패밀리 생성 + AT·RT 발급, 재발급
- [ ] `AuthService.reissue` + `POST /api/auth/reissue`: 반환값별 HTTP·쿠키 처리(§2.4 표), `no-store`
- [ ] reissue 시 DB에서 회원 status 확인(ACTIVE 아니면 패밀리 폐기)
- [ ] `OriginCheckFilter`(§2.6) — apiChain에 JWT 필터보다 앞에 등록
- [ ] `js/api.js`: AT 모듈 변수, fetch 래퍼(Bearer·`X-Requested-With`), 401 → reissue → 1회 재시도, **single-flight + Web Locks(미지원 시 폴백)**, 409 → 300ms 후 1회 재시도
- [ ] `success.html` + `js/success.js`: §2.8 규칙(로드 시 1회 reissue, bfcache·prerender 처리), me 표시(로그인 방식 한글 표기), [AT 재발급 테스트], [보호 API 호출 테스트], 결과 로그 영역

**구현 파일**: `auth/service/TokenService`, `auth/service/AuthService`, `auth/redis/RefreshTokenStore`, `auth/dto/TokenResponse`, `global/config/CookieProperties`, `global/config/RedisConfig`, `global/security/OriginCheckFilter`, `global/exception/AuthStoreUnavailableException`, `resources/redis/create_family.lua`, `reissue.lua`, `static/success.html`, `js/api.js`, `js/success.js`
**테스트 (자동, Testcontainers Redis)** — grace 설정별 **테스트 클래스 분리**
- `ReissueStrictTest` (`reuse-grace-period=0s`)
  - 정상 재발급: 200, 새 RT ≠ 기존, `rt:old` USED(next=new), `fam.cur=new`
  - 기존 RT 재사용 즉시 → `REUSE_DETECTED` 401, fam REVOKED, **정상 사용자의 최신 RT도 401**
  - 동시 재발급 10스레드(`CountDownLatch`) → 200 정확히 1건, 나머지 401(REUSE), 이후 패밀리 REVOKED
- `ReissueGraceTest` (`reuse-grace-period=3s`, 고정 Clock)
  - grace 이내 재사용 → 409, 쿠키 변경 없음, fam ACTIVE 유지
  - Clock을 grace+1ms 진행 후 재사용 → REUSE_DETECTED, fam REVOKED
  - 동시 재발급 10스레드 → 200 1건, 나머지 409, fam ACTIVE, `fam.cur`가 200 응답의 jti와 일치
- `ReissueIntegrityTest`: rt 키 없음 → NOT_FOUND 401 / fam 키 삭제 → REVOKED 401 / rt.mid 불일치 → INTEGRITY, fam REVOKED / absExp 60초 전 → SESSION_EXPIRED / fam TTL이 회전 후에도 absExp 그대로(`PEXPIRETIME` 또는 `PTTL`로 확인)
- `OriginCheckFilterTest`: Origin 없음·불일치·`null`·헤더 누락 → 403, 정상 → 통과, GET은 미검사
- 쿠키 속성 검증: HttpOnly, SameSite=Lax, Path=/api/auth, Max-Age = absExp−now
**수동**: curl `-c/-b`로 RTR·재사용(6초 대기) 확인, 브라우저 탭 2개 동시 새로고침(Web Locks) → 둘 다 로그인 유지
**완료 기준**: 위 테스트 통과, `redis-cli`로 키·상태·TTL이 §2.2와 일치

---

### Phase 4. 로그아웃 + 패밀리 즉시 차단 + rate limit + 장애 대응 — 11~16h · High → **MVP-2**
**목표**: 로그아웃·재사용 탐지 시 패밀리의 모든 AT·RT가 즉시 무효화되고, 로그인 무차별 대입이 제한되며, Redis 장애 시 안전하게 실패한다.
**선행 조건**: P3

**체크리스트**
- [ ] `redis/access_check.lua` + `AccessTokenStateStore`: `bl:at` 존재 + `fam.st` 확인(§2.3)
- [ ] `JwtAuthenticationFilter`에 상태 확인 연결(**요구 1 — P6에서 이동**), Redis 예외 시 **직접 503 작성, 체인 중단**
- [ ] `POST /api/auth/logout`: 제시된 AT가 서명 유효하면 `bl:at` 등록(TTL=exp−now), RT로 fam REVOKED(LOGOUT) + rt 삭제, 쿠키 삭제, 204, `no-store`
  - AT 없음·만료여도 RT 폐기 수행 / RT도 없으면 204(쿠키 삭제)
  - Redis 장애 → 503, **쿠키 유지**(§2.9)
- [ ] `redis/rate_limit.lua` + `LoginRateLimiter`(§2.10 login·signup 키), `AuthService.login`에 순서대로 적용, 429 + `Retry-After`
- [ ] `GlobalExceptionHandler`: `AuthStoreUnavailableException` → 503, `RateLimitExceededException` → 429
- [ ] 프런트: 로그아웃 버튼 → 성공 시 AT 변수 null + `location.replace('/login.html')`, 503 시 안내·재시도, 429 시 fail.html, API 503 안내(토큰 유지)

**구현 파일**: `auth/redis/AccessTokenStateStore`, `auth/redis/LoginRateLimiter`, `resources/redis/access_check.lua`, `rate_limit.lua`, `global/exception/RateLimitExceededException`, `AuthController`(logout), `JwtAuthenticationFilter`(수정), `js/success.js`, `js/login.js`(429 처리)
**테스트 (자동)**
- 로그아웃 후 **같은 패밀리의 모든 AT**(로그아웃에 쓴 AT, 그 전에 발급된 AT) → 401 `TOKEN_REVOKED`
- 로그아웃 후 기존 RT → 401, 쿠키 삭제 헤더 확인
- 재사용 탐지 후 **기존에 발급된 AT도 즉시 401**(fid 확인)
- 다른 패밀리(다른 기기 로그인)는 영향 없음
- `bl:at` TTL ≤ AT 남은 수명, fam 키 삭제 시 AT 401(`FAMILY_MISSING`)
- rate limit: IP+아이디 5회 실패 → 6회째 429 / 다른 IP의 같은 아이디는 로그인 가능(잠금 DoS 방어) / 존재하지 않는 아이디도 동일 429·Retry-After / 성공 시 카운터 초기화 / 카운터 키에 TTL 존재 / IP 20회/분
- Redis 장애(`@MockitoBean` 또는 `StringRedisTemplate` 예외 주입 — 필터·서비스 각각): 보호 API 503, reissue 503, login 503, logout 503 + 쿠키 미삭제, **어떤 경우에도 200·익명 통과 없음**
- Redis 장애 실측(Testcontainers 컨테이너 stop): 보호 API 503
**수동**: `docker compose stop redis` → 브라우저 안내 확인 → start 후 복구 / `redis-cli TTL` 확인
**완료 기준**: 위 테스트 통과, 로그아웃 직후 같은 패밀리 AT·RT 전부 401 → **태그 `mvp-2`**

---

### Phase 5. 네이버·카카오 소셜 로그인 — 12~20h · High → **MVP-3**
**목표**: 소셜 로그인 성공 시 자체 JWT를 발급하고 이후 흐름은 일반 로그인과 동일하다.
**선행 조건**: P4, 콘솔 등록 완료(Redirect URI, 네이버 테스터 등록)

**체크리스트**
- [ ] `application.yml` registration·provider(§4.3), `client_secret_post`, user-name-attribute(네이버 `response`, 카카오 `id`)
- [ ] `OAuth2UserInfo` 인터페이스 + `NaverUserInfo`, `KakaoUserInfo`(§2.7 정규화, 이메일·닉네임 없음 처리)
- [ ] `CustomOAuth2UserService`: (provider, provider_id) 조회 → 없으면 `createSocial` 저장(동시 최초 로그인 UNIQUE 위반 시 재조회), Provider AT는 저장·전달하지 않음
- [ ] `PrincipalDetails`(memberId만 보관)
- [ ] `OAuth2SuccessHandler`: 패밀리 생성(lt=NAVER/KAKAO) + RT 쿠키 → `session.invalidate()` + JSESSIONID 만료 쿠키 → 302 `/success.html`(`no-store`). Redis 장애 시 fail.html
- [ ] `OAuth2FailureHandler`: 세션 무효화 → `access_denied`면 `SOCIAL_CANCELLED`, 그 외(state 불일치 `authorization_request_not_found` 포함) `SOCIAL_FAILED`. `error_description`은 URL에 싣지 않음
- [ ] oauth2Chain 완성(§2.5), 세션 타임아웃 5분, JSESSIONID 쿠키 속성, `/oauth2/authorization/**` IP rate limit
- [ ] login.html 소셜 버튼(`<a href="/oauth2/authorization/naver">`)

**구현 파일**: `oauth/CustomOAuth2UserService`, `oauth/userinfo/OAuth2UserInfo`, `NaverUserInfo`, `KakaoUserInfo`, `oauth/PrincipalDetails`, `oauth/OAuth2SuccessHandler`, `oauth/OAuth2FailureHandler`, `SecurityConfig`(oauth2Chain), `application.yml`, `static/login.html`
**테스트 (자동)**
- `NaverUserInfoTest`/`KakaoUserInfoTest`: 공식 문서 형태의 JSON 고정 → 매핑, 이메일 없음, 닉네임 없음
- `CustomOAuth2UserServiceTest`(TC MySQL): 최초 로그인 1건 생성 / 재로그인 추가 생성 없음 / **같은 이메일의 LOCAL 회원 존재 시 별도 계정 생성·LOCAL 계정 변경 없음** / 동시 최초 로그인 2건 → 회원 1건
- 성공 핸들러: 302 `/success.html`, Location에 토큰 문자열 없음, RT 쿠키 설정, 세션 무효화, `SPRING_SECURITY_CONTEXT` 세션 미저장
- 콜백 `?error=access_denied` → `/fail.html?error=SOCIAL_CANCELLED`
- 세션 없이 `?code=x&state=y` → `/fail.html?error=SOCIAL_FAILED`, 토큰 엔드포인트 호출 없음
- 소셜로 발급된 RT로 reissue·logout이 일반 로그인과 동일하게 동작, me의 loginType=KAKAO/NAVER
**수동**: 두 Provider 최초·재로그인, 동의 취소, 콜백 state 변조, 새로고침 후 정보 유지, Chrome·Firefox·Safari
**완료 기준**: 위 테스트 통과, 두 Provider로 success.html에 사용자 정보·로그인 방식 표시 → **태그 `mvp-3`**

---

### Phase 6. 보안 하드닝 + 문서화 — 6~10h · Low
**목표**: 공통 보안 헤더·로그 위생을 마무리하고 README만으로 재현·이해 가능하게 한다.
**선행 조건**: P5

**체크리스트**
- [ ] 전역 보안 헤더(§2.11) — 세 체인 공통 적용 메서드
- [ ] 로그 점검: 로그인·재발급·로그아웃·OAuth 로그에 민감정보 없음, 보안 이벤트 로그(재사용 탐지, 무결성 위반, rate limit 초과, 패밀리 폐기)
- [ ] prod 프로파일 기동 검증(`cookie.secure`, 허용 Origin 비어있지 않음)
- [ ] Safari의 localhost Secure 쿠키 실측 → local 설정 확정
- [ ] README 작성(§6)
- [ ] (선택) 앱 Dockerfile, gitleaks

**구현 파일**: `SecurityConfig`(헤더), `logback-spring.xml`(선택), `README.md`, `docs/devlog/*`
**테스트**: `OutputCaptureExtension`으로 로그에 비밀번호·토큰·code 미포함 / MockMvc로 응답 헤더(CSP 등) 확인 / 새 클론에서 README 절차 스모크 테스트
**완료 기준**: 새 환경에서 README만으로 P1~P5 시나리오 재현 → **태그 `v1.0`**

### 일정 요약
| Phase | 시간 | 누적 |
|---|---|---|
| P0 | 3~6h | 3~6h |
| P1 | 7~11h | 10~17h |
| P2 (MVP-1) | 8~12h | 18~29h |
| P3 | 12~18h | 30~47h |
| P4 (MVP-2) | 11~16h | 41~63h |
| P5 (MVP-3) | 12~20h | 53~83h |
| P6 | 6~10h | **59~93h** |

---

## 4. 네이버·카카오 콘솔 및 Provider 설정

### 4.1 카카오 (공식 문서 "카카오 로그인 > 사전 설정", "REST API" 기준)
1. 앱 생성 → 플랫폼 Web 도메인 `http://localhost:8080`
2. **카카오 로그인 > 사용 설정 ON** (OFF: `KOE004`)
3. **리다이렉트 URI** `http://localhost:8080/login/oauth2/code/kakao` (불일치: `KOE006`)
4. **동의항목**: 닉네임. 이메일은 비즈 앱 전환·심사(영업일 3~5일) 필요 → **기본 설계는 이메일 없음**
5. **앱 > 플랫폼 키 > REST API 키** = `client-id`, 같은 위치 **클라이언트 시크릿** = `client-secret`(토큰 요청 본문에 전달)
6. 취소 시 `redirect_uri?error=access_denied&error_description=…&state=…`
7. 사용자 정보 `GET https://kapi.kakao.com/v2/user/me` → `id`, `kakao_account.email`, `kakao_account.is_email_verified`, `kakao_account.profile.nickname`

### 4.2 네이버
1. 애플리케이션 등록 → 사용 API **네이버 로그인**
2. 제공 정보: 별명(필수), 이메일(선택)
3. 서비스 URL `http://localhost:8080`, **Callback URL** `http://localhost:8080/login/oauth2/code/naver`(대소문자 정확히)
4. **"개발 중" 상태에서는 등록한 테스터 계정만 로그인 가능** → 본인 ID 등록, 외부 공개 시에만 검수
5. 프로필 응답은 `{resultcode, message, response:{id, nickname, email}}` 형태
6. 🔍 developers.naver.com은 자동 조회가 차단되어 공식 페이지와 직접 대조하지 못했다. P0에서 브라우저로 메뉴명·엔드포인트 확인

### 4.3 엔드포인트
| | 네이버 | 카카오 |
|---|---|---|
| authorization | `https://nid.naver.com/oauth2.0/authorize` | `https://kauth.kakao.com/oauth/authorize` |
| token | `https://nid.naver.com/oauth2.0/token` | `https://kauth.kakao.com/oauth/token` |
| user-info | `https://openapi.naver.com/v1/nid/me` | `https://kapi.kakao.com/v2/user/me` |
| user-name-attribute | `response` | `id` |
| scope | 콘솔 제공 정보로 결정 | `profile_nickname` (이메일 권한 승인 시 `account_email` 추가) |

---

## 5. 핵심 흐름 다이어그램

### 5.1 재발급과 동시성
```mermaid
sequenceDiagram
  autonumber
  participant T1 as 탭 A
  participant T2 as 탭 B
  participant S as 서버
  participant R as Redis(reissue.lua)
  T1->>T1: navigator.locks.request('auth-reissue')
  T2->>T2: 같은 lock 대기
  T1->>S: POST /reissue (RT1)
  S->>R: RT1 ACTIVE → USED, RT2 ACTIVE
  R-->>S: OK
  S-->>T1: 200 AT + Set-Cookie RT2
  T1->>T1: lock 해제
  T2->>S: POST /reissue (쿠키 = RT2)
  S->>R: RT2 ACTIVE → USED, RT3
  S-->>T2: 200
  Note over T1,T2: Web Locks 미지원·응답 경합 시 RT1 재전송 → 3초 이내 409(패밀리 유지), 이후 REUSE_DETECTED(패밀리 폐기)
```

### 5.2 패밀리 단위 즉시 차단
```mermaid
sequenceDiagram
  autonumber
  actor A as 공격자(RT1 탈취)
  actor V as 사용자
  participant S as 서버
  participant R as Redis
  V->>S: reissue(RT1) → AT2, RT2
  A->>S: reissue(RT1) [3초 경과]
  S->>R: RT1 USED + grace 초과 → fam REVOKED
  S-->>A: 401 RT_REUSE_DETECTED
  V->>S: GET /api/members/me (AT2, fid=f1)
  S->>R: access_check.lua → fam f1 REVOKED
  S-->>V: 401 TOKEN_REVOKED → 재로그인
```

### 5.3 OAuth 로그인 → success.html
```mermaid
sequenceDiagram
  autonumber
  participant B as 브라우저
  participant OC as oauth2Chain
  participant P as 네이버/카카오
  participant API as apiChain
  B->>OC: GET /oauth2/authorization/kakao
  OC->>OC: state 생성 → 임시 세션 저장
  OC-->>B: 302 Provider (JSESSIONID, SameSite=Lax)
  B->>P: 로그인·동의
  P-->>B: 302 /login/oauth2/code/kakao?code&state
  B->>OC: 콜백 (OriginCheckFilter 미적용, state로 검증)
  OC->>P: code → Provider AT (서버 내부에서만 사용)
  OC->>OC: 회원 조회/생성 → 패밀리·RT 생성 → 세션 무효화
  OC-->>B: 302 /success.html + RT 쿠키 (URL에 토큰 없음)
  B->>API: POST /api/auth/reissue (Origin·헤더 검사)
  API-->>B: 200 AT → 메모리
  B->>API: GET /api/members/me
```

---

## 6. README 구성 (설계 결정 기록 포함)
1. 소개·학습 목표·MVP 단계
2. 기술 스택·버전·선정 이유(결정 1의 근거)
3. 빠른 시작(사전 요구사항, `.env`, compose, bootRun, 콘솔 설정)
4. 아키텍처·필터 체인 구조
5. 인증 흐름(일반·재발급·재사용 탐지·로그아웃·OAuth 다이어그램)
6. Redis 키·상태·TTL·유실 정책
7. API 명세와 오류 코드표
8. **설계 결정 기록(ADR 요약)** — 각 항목: *결정 / 고려한 대안 / 선택 이유 / 잔여 위험*
   - Boot 버전 · RT를 JWT로(vs opaque) · 단일 member 테이블 · 패밀리 단위 무효화와 매 요청 Redis 조회 · grace 3초+Web Locks · 필터 체인 3분할 · Origin 검사 vs CSRF 토큰 · SameSite=Lax · success.html reissue 1회 · 소셜 이메일 비통합(provider_email) · rate limit 키 설계 · fail-closed와 503 · 로그아웃 503 시 쿠키 유지
9. 테스트 전략·실행 방법·curl 모음·결과 요약
10. 보안 위협·대응표, **잔여 위험 목록**(§7)
11. 트러블슈팅(KOE004/006, 네이버 개발 중, Safari Secure 쿠키, 503, 409)
12. Phase devlog 링크, 향후 과제

---

## 7. 보안 요구 간 충돌 재검토 결과

| # | 충돌·긴장 관계 | 해소 방법 |
|---|---|---|
| 1 | 요구 7(storage·URL 금지) ↔ 요구 8(페이지 이동 후 사용자 정보 표시) | success.html 로드 시 reissue 1회. RT 회전 비용 수용(§2.8) |
| 2 | 요구 9(원문 RT 미저장) ↔ 응답 유실 시 같은 새 토큰 재전달 | 재전달하지 않고 409/REUSE로 처리, 응답 유실 오탐을 잔여 위험으로 문서화 |
| 3 | 요구 3(grace 2~3초) ↔ 2차 검토 권고(5초) | 요구사항 우선, 기본 3초 + 설정값. 오탐 관찰 시 조정 |
| 4 | 요구 14(fail-closed) ↔ 로그아웃 UX | 503 + 쿠키 유지 + 재시도. 장애 중엔 남은 쿠키로도 접근 불가 |
| 5 | 요구 12(rate limit) ↔ 계정 잠금 DoS·열거 | IP+아이디 짧은 잠금, 아이디 전체는 높은 임계치, 미존재 아이디 동일 처리 |
| 6 | 요구 4(API STATELESS) ↔ OAuth state 세션 필요 | 체인 분리, state 보관 동안만 세션, 핸들러에서 무효화 |
| 7 | 요구 5(CSRF) ↔ OAuth 콜백(외부 GET) | 콜백은 OriginCheck 미적용, state로 방어, JSESSIONID는 Lax |
| 8 | 요구 1(fid 즉시 차단) ↔ JWT stateless 이점 | 의도적 선택, Lua 1회로 조회 비용 최소화 |
| 9 | 시계 오차 허용 ↔ 블랙리스트 TTL | 허용 오차 0초. 바꾸면 TTL에 같은 값 가산 |
| 10 | 절대 만료(7일) ↔ 만료 직전 짧은 AT | 60초 미만 남으면 재발급 대신 재로그인 |
| 11 | noeviction ↔ rate limit 키 폭증 | 짧은 TTL·키 해시화, 메모리 상한·모니터링, 한계 도달 시 503 |
| 12 | 단일 member 테이블 ↔ 향후 계정 연동 | 범위 외로 명시, 연동 추가 시 `social_account` 분리 마이그레이션 |

### 잔여 위험 (README에 그대로 기재)
- XSS가 발생하면 공격자가 사용자 브라우저에서 reissue를 호출해 AT를 얻을 수 있음 → CSP·출력 이스케이프가 근본 대책
- 응답 유실 시 정상 사용자의 패밀리 폐기 가능
- AOF everysec 크래시로 최대 1초분의 폐기 기록 유실 가능
- 회원 단위 일괄 폐기 수단 없음(탈퇴·비밀번호 변경이 범위 외라 현재는 영향 없음, 결정 6에서 제외 확정)
- 단일 노드 Redis·단일 앱 인스턴스 전제(세션·Lua 멀티키)
- LOCAL 이메일 소유권 미검증

---

## 8. 확정된 결정 (2026-11-27 승인)
| # | 결정 | 확정 내용 |
|---|---|---|
| 1 | Spring Boot 버전 | **Spring Boot 4.1.3 + Java 21 LTS** (로컬 설치된 Corretto 21 사용, 4.1 라인 최신 GA). 상세 근거는 `docs/devlog/phase-0.md` |
| 5 | 가입 중복 응답 | 아이디 중복은 필드별 응답, 이메일 중복은 단일 메시지 "입력한 정보로 가입할 수 없습니다", 둘 다 IP rate limit |
| 6 | 회원별 패밀리 인덱스·동시 세션 상한 | **제외** (범위 외, 잔여 위험으로 README에 기록) |
| - | grace 기본값 | 3초 |
| - | RT 형식 | JWT(별도 키, `rt+jwt`) |
