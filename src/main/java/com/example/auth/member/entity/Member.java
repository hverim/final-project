package com.example.auth.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 회원. 일반(LOCAL) 회원과 소셜(NAVER/KAKAO) 회원을 한 테이블에 저장한다(계획서 §2.7).
 * <p>
 * 생성자 대신 정적 팩토리 {@link #createLocal}, {@link #createSocial} 만 열어 두어
 * 로그인 방식별로 필수·금지 컬럼이 항상 맞게 채워지도록 한다. 같은 규칙을 DB CHECK 제약(ck_member_identity)도 강제한다.
 */
@Entity
@Table(name = "member")
public class Member {

	static final int NICKNAME_MAX_LENGTH = 50;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(length = 20)
	private String username;

	/** BCrypt 해시. 원문 비밀번호는 저장하지 않는다. */
	@Column(length = 255)
	private String password;

	/** LOCAL 회원 전용. 소유권을 검증하지 않은 값이므로 비밀번호 재설정 등의 신뢰 근거로 쓰지 않는다. */
	@Column(length = 255)
	private String email;

	// Hibernate는 MySQL에서 enum 을 MySQL ENUM 타입으로 매핑하려 하므로, VARCHAR 컬럼과 맞도록 명시한다.
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(length = 10)
	private Provider provider;

	@Column(name = "provider_id", length = 100)
	private String providerId;

	/** 소셜 제공자가 준 이메일. 표시용으로만 쓰고 인증·조회·중복 검사에는 절대 쓰지 않는다. */
	@Column(name = "provider_email", length = 255)
	private String providerEmail;

	@Column(length = NICKNAME_MAX_LENGTH)
	private String nickname;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "login_type", length = 10, nullable = false)
	private LoginType loginType;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(length = 20, nullable = false)
	private Role role;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(length = 20, nullable = false)
	private MemberStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Member() {
		// JPA 전용
	}

	private Member(LoginType loginType) {
		this.loginType = loginType;
		this.role = Role.ROLE_USER;
		this.status = MemberStatus.ACTIVE;
	}

	/**
	 * 일반 회원 생성. 입력값의 형식 검증과 정규화(소문자 변환 등)는 요청 DTO 단계에서 끝났다고 가정하고,
	 * 여기서는 필수 값이 빠지지 않았는지만 확인한다.
	 *
	 * @param encodedPassword 이미 해시된 비밀번호
	 */
	public static Member createLocal(String username, String encodedPassword, String email, String nickname) {
		Member member = new Member(LoginType.LOCAL);
		member.username = requireText(username, "username");
		member.password = requireText(encodedPassword, "encodedPassword");
		member.email = requireText(email, "email");
		member.nickname = sanitizeNickname(nickname);
		return member;
	}

	/**
	 * 소셜 회원 생성. 회원 식별은 (provider, providerId) 로만 한다.
	 * 닉네임이 없거나 쓸 수 없는 값이면 제공자별 기본 닉네임을 쓴다.
	 */
	public static Member createSocial(Provider provider, String providerId, String providerEmail, String nickname) {
		Objects.requireNonNull(provider, "provider");
		Member member = new Member(provider.loginType());
		member.provider = provider;
		member.providerId = requireText(providerId, "providerId");
		member.providerEmail = (providerEmail == null || providerEmail.isBlank()) ? null : providerEmail.strip();
		String sanitized = sanitizeNickname(nickname);
		member.nickname = sanitized != null ? sanitized : provider.defaultNickname();
		return member;
	}

	/**
	 * 제어문자를 지우고 앞뒤 공백을 없앤 뒤 최대 길이로 자른다. 결과가 비면 null.
	 * 화면에는 textContent 로만 출력하므로 HTML 이스케이프는 여기서 하지 않는다(저장 값 원형 유지).
	 */
	static String sanitizeNickname(String nickname) {
		if (nickname == null) {
			return null;
		}
		String cleaned = nickname.replaceAll("\\p{Cntrl}", "").strip();
		if (cleaned.isEmpty()) {
			return null;
		}
		if (cleaned.codePointCount(0, cleaned.length()) > NICKNAME_MAX_LENGTH) {
			// 이모지 같은 서로게이트 쌍이 반으로 잘리지 않도록 코드 포인트 단위로 자른다.
			cleaned = cleaned.substring(0, cleaned.offsetByCodePoints(0, NICKNAME_MAX_LENGTH));
		}
		return cleaned;
	}

	private static String requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
		return value;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public boolean isActive() {
		return status == MemberStatus.ACTIVE;
	}

	public Long getId() {
		return id;
	}

	public String getUsername() {
		return username;
	}

	public String getPassword() {
		return password;
	}

	public String getEmail() {
		return email;
	}

	public Provider getProvider() {
		return provider;
	}

	public String getProviderId() {
		return providerId;
	}

	public String getProviderEmail() {
		return providerEmail;
	}

	public String getNickname() {
		return nickname;
	}

	public LoginType getLoginType() {
		return loginType;
	}

	public Role getRole() {
		return role;
	}

	public MemberStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
