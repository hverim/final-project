package com.example.auth.member.dto;

import com.example.auth.global.validation.InputNormalizer;
import com.example.auth.global.validation.MaxBytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청. compact 생성자에서 정규화한 뒤 Bean Validation 이 검증한다.
 * 비밀번호는 정규화하지 않는다(공백도 비밀번호의 일부).
 */
public record SignupRequest(
		@NotBlank(message = "필수 값입니다.")
		@Pattern(regexp = UsernamePolicy.REGEX, message = UsernamePolicy.MESSAGE)
		String username,

		@NotNull(message = "필수 값입니다.")
		@Size(min = 8, message = "8자 이상 입력해 주세요.")
		@MaxBytes(72)
		String password,

		@NotBlank(message = "필수 값입니다.")
		@Email(message = "이메일 형식이 올바르지 않습니다.")
		@Size(max = 255, message = "최대 255자까지 입력할 수 있습니다.")
		String email,

		@Size(max = 50, message = "최대 50자까지 입력할 수 있습니다.")
		@Pattern(regexp = "^\\P{Cntrl}*$", message = "사용할 수 없는 문자가 포함되어 있습니다.")
		String nickname) {

	public SignupRequest {
		username = InputNormalizer.identifier(username);
		email = InputNormalizer.identifier(email);
		nickname = InputNormalizer.optionalText(nickname);
	}

	/** 비밀번호가 로그·예외 메시지에 찍히지 않도록 toString 에서 제외한다. */
	@Override
	public String toString() {
		return "SignupRequest[username=" + username + ", email=" + email + ", nickname=" + nickname + "]";
	}

}
