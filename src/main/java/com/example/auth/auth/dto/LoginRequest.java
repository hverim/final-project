package com.example.auth.auth.dto;

import com.example.auth.global.validation.InputNormalizer;
import com.example.auth.global.validation.MaxBytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 로그인 요청.
 * <p>
 * 아이디 형식(패턴)은 검사하지 않는다. 형식이 틀린 아이디는 어차피 존재하지 않으므로 "없는 계정"과 같은 401 이 된다.
 * 비밀번호 72바이트 상한은 반드시 검사한다. 없으면 BCrypt 가 예외를 던져 500 이 된다.
 * 이 검사는 계정 조회 전에 수행되므로 계정 존재 여부와 무관하게 같은 400 이 나온다.
 */
public record LoginRequest(
		@NotBlank(message = "필수 값입니다.")
		@Size(max = 100, message = "최대 100자까지 입력할 수 있습니다.")
		String username,

		@NotNull(message = "필수 값입니다.")
		@Size(min = 1, message = "필수 값입니다.")
		@MaxBytes(72)
		String password) {

	public LoginRequest {
		username = InputNormalizer.identifier(username);
	}

	@Override
	public String toString() {
		return "LoginRequest[username=" + username + "]";
	}

}
