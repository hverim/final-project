package com.example.auth.global.security;

import com.example.auth.member.entity.Member;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 인증된 회원 정보. 로그인 응답과 이후 JWT 발급(Phase 2)에 필요한 memberId 를 담는다.
 * 비밀번호 해시는 인증 직후 ProviderManager 가 {@link #eraseCredentials()} 로 지운다.
 */
public final class MemberPrincipal implements UserDetails, CredentialsContainer {

	private final Long memberId;
	private final String username;
	private String password;
	private final List<GrantedAuthority> authorities;

	private MemberPrincipal(Long memberId, String username, String password, List<GrantedAuthority> authorities) {
		this.memberId = memberId;
		this.username = username;
		this.password = password;
		this.authorities = authorities;
	}

	public static MemberPrincipal from(Member member) {
		return new MemberPrincipal(member.getId(), member.getUsername(), member.getPassword(),
				List.of(new SimpleGrantedAuthority(member.getRole().name())));
	}

	public Long getMemberId() {
		return memberId;
	}

	@Override
	public String getUsername() {
		return username;
	}

	@Override
	public String getPassword() {
		return password;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return authorities;
	}

	@Override
	public void eraseCredentials() {
		this.password = null;
	}

	@Override
	public String toString() {
		return "MemberPrincipal[memberId=" + memberId + "]";
	}

}
