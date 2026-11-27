package com.example.auth.global.security;

import com.example.auth.global.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/** 인증 없이 보호 API 에 접근하면 로그인 페이지 리다이렉트 대신 JSON 401 을 준다. */
@Component
public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final ErrorResponseWriter writer;

	public JsonAuthenticationEntryPoint(ErrorResponseWriter writer) {
		this.writer = writer;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		writer.write(response, ErrorCode.UNAUTHORIZED);
	}

}
