package com.example.auth.global.security;

import com.example.auth.member.entity.LoginType;
import com.example.auth.member.entity.Member;
import com.example.auth.member.repository.MemberRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일반 로그인용 회원 조회.
 * <p>
 * 로그인할 수 없는 회원(소셜 회원, 탈퇴 회원)은 모두 "없는 회원"으로 처리한다.
 * {@code DisabledException} 처럼 다른 예외를 쓰면 DaoAuthenticationProvider 가 비밀번호 비교 없이 바로 실패해
 * 응답 시간 차이로 계정 존재가 드러난다. "없는 회원" 경로는 DaoAuthenticationProvider 가
 * 더미 해시와 비교(mitigateAgainstTimingAttack)해 정상 회원과 응답 시간을 비슷하게 맞춰 준다.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

	private final MemberRepository memberRepository;

	public CustomUserDetailsService(MemberRepository memberRepository) {
		this.memberRepository = memberRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String username) {
		return memberRepository.findByUsername(username)
				.filter(member -> member.getLoginType() == LoginType.LOCAL)
				.filter(Member::isActive)
				.map(MemberPrincipal::from)
				.orElseThrow(() -> new UsernameNotFoundException("member not found"));
	}

}
