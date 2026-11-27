package com.example.auth.global.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 비밀번호 72바이트 상한이 왜 필요한지와, 검증기가 바이트 기준으로 동작하는지 확인한다.
 */
class PasswordLengthPolicyTest {

	private final MaxBytesValidator validator = validatorOf(72);

	@Test
	void bcryptRejectsPasswordsLongerThan72Bytes() {
		// 이 동작 때문에 요청 단계에서 72바이트 초과를 막지 않으면 로그인·가입이 500 이 된다.
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

		assertThat(encoder.matches("a".repeat(72), encoder.encode("a".repeat(72)))).isTrue();
		assertThatThrownBy(() -> encoder.encode("a".repeat(73))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void countsUtf8BytesNotCharacters() {
		assertThat(validator.isValid("a".repeat(72), null)).isTrue();
		assertThat(validator.isValid("a".repeat(73), null)).isFalse();
		// 한글은 UTF-8 로 3바이트: 24자 = 72바이트(통과), 25자 = 75바이트(거부). @Size(max=72) 로는 못 막는다.
		assertThat(validator.isValid("가".repeat(24), null)).isTrue();
		assertThat(validator.isValid("가".repeat(25), null)).isFalse();
		assertThat(validator.isValid(null, null)).isTrue();
	}

	private static MaxBytesValidator validatorOf(int max) {
		MaxBytesValidator v = new MaxBytesValidator();
		v.initialize(new MaxBytes() {
			@Override
			public int value() {
				return max;
			}

			@Override
			public String message() {
				return "";
			}

			@Override
			public Class<?>[] groups() {
				return new Class<?>[0];
			}

			@SuppressWarnings("unchecked")
			@Override
			public Class<? extends jakarta.validation.Payload>[] payload() {
				return new Class[0];
			}

			@Override
			public Class<? extends java.lang.annotation.Annotation> annotationType() {
				return MaxBytes.class;
			}
		});
		return v;
	}

}
