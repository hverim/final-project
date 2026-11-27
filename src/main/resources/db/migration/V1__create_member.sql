-- 회원 테이블 (계획서 §2.7)
-- LOCAL 회원: username/password/email 필수, provider 정보 없음
-- 소셜 회원(NAVER/KAKAO): provider/provider_id 필수, username/password/email 없음
--   * 소셜 이메일은 provider_email 에 표시용으로만 저장하며 인증·조회·중복검사에 사용하지 않는다.
--   * 이메일이 같다는 이유로 계정을 통합하지 않는다.
CREATE TABLE member (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    username       VARCHAR(20)  NULL,
    password       VARCHAR(255) NULL,
    email          VARCHAR(255) NULL,
    provider       VARCHAR(10)  NULL,
    provider_id    VARCHAR(100) NULL,
    provider_email VARCHAR(255) NULL,
    nickname       VARCHAR(50)  NULL,
    login_type     VARCHAR(10)  NOT NULL,
    role           VARCHAR(20)  NOT NULL DEFAULT 'ROLE_USER',
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    CONSTRAINT pk_member PRIMARY KEY (id),
    -- MySQL UNIQUE 는 NULL 중복을 허용하므로 소셜 회원의 NULL username/email 은 여러 건 가능하다.
    CONSTRAINT uk_member_username UNIQUE (username),
    CONSTRAINT uk_member_email UNIQUE (email),
    CONSTRAINT uk_member_provider UNIQUE (provider, provider_id),
    CONSTRAINT ck_member_login_type CHECK (login_type IN ('LOCAL', 'NAVER', 'KAKAO')),
    CONSTRAINT ck_member_role CHECK (role IN ('ROLE_USER', 'ROLE_ADMIN')),
    CONSTRAINT ck_member_status CHECK (status IN ('ACTIVE', 'WITHDRAWN')),
    -- 로그인 방식별 필수/금지 컬럼을 DB 수준에서 강제해 잘못된 상태의 행이 저장되지 않게 한다.
    CONSTRAINT ck_member_identity CHECK (
        (login_type = 'LOCAL'
            AND username IS NOT NULL AND password IS NOT NULL AND email IS NOT NULL
            AND provider IS NULL AND provider_id IS NULL AND provider_email IS NULL)
        OR
        (login_type IN ('NAVER', 'KAKAO')
            AND provider = login_type AND provider_id IS NOT NULL
            AND username IS NULL AND password IS NULL AND email IS NULL)
    )
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
