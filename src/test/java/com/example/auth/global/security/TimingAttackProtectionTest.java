package com.example.auth.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 없는 아이디로 로그인해도 비밀번호 해시 비교가 실행되는지 확인한다.
 * 비교를 건너뛰면 "없는 아이디"가 훨씬 빨리 응답해 응답 시간으로 계정 존재 여부를 알아낼 수 있다.
 * 실제 시간을 재면 테스트가 불안정해지므로, 비교 호출 여부로 검증한다.
 */
class TimingAttackProtectionTest {

	@Test
	void unknownUserStillRunsPasswordComparison() {
		CountingPasswordEncoder encoder = new CountingPasswordEncoder();
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(username -> {
			throw new UsernameNotFoundException("member not found");
		});
		provider.setPasswordEncoder(encoder);

		assertThatThrownBy(() -> provider.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated("nobody", "password123")))
				// hideUserNotFoundExceptions 기본값 덕분에 "없는 사용자"도 "비밀번호 틀림"과 같은 예외가 된다.
				.isExactlyInstanceOf(BadCredentialsException.class);
		assertThat(encoder.matchesCalls.get()).isEqualTo(1);
	}

	static final class CountingPasswordEncoder implements PasswordEncoder {

		private final PasswordEncoder delegate = new BCryptPasswordEncoder(4);

		final AtomicInteger matchesCalls = new AtomicInteger();

		@Override
		public String encode(CharSequence rawPassword) {
			return delegate.encode(rawPassword);
		}

		@Override
		public boolean matches(CharSequence rawPassword, String encodedPassword) {
			matchesCalls.incrementAndGet();
			return delegate.matches(rawPassword, encodedPassword);
		}

	}

}
