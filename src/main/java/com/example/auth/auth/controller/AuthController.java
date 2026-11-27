package com.example.auth.auth.controller;

import com.example.auth.auth.dto.LoginRequest;
import com.example.auth.auth.dto.LoginResponse;
import com.example.auth.global.security.MemberPrincipal;
import com.example.auth.member.dto.SignupRequest;
import com.example.auth.member.dto.SignupResponse;
import com.example.auth.member.service.MemberService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final MemberService memberService;
	private final AuthenticationManager authenticationManager;

	public AuthController(MemberService memberService, AuthenticationManager authenticationManager) {
		this.memberService = memberService;
		this.authenticationManager = authenticationManager;
	}

	@PostMapping("/signup")
	@ResponseStatus(HttpStatus.CREATED)
	public SignupResponse signup(@Valid @RequestBody SignupRequest request) {
		return new SignupResponse(memberService.signup(request));
	}

	/**
	 * 아이디·비밀번호 인증. Phase 1은 토큰 없이 memberId 만 돌려준다(Phase 2에서 Access Token 발급).
	 * 인증 실패 예외는 GlobalExceptionHandler 가 계정 존재 여부와 무관한 같은 401 로 바꾼다.
	 * 응답 캐시 금지 헤더(Cache-Control: no-store 등)는 Spring Security 기본 헤더가 붙인다.
	 */
	@PostMapping("/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request) {
		Authentication authentication = authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
		MemberPrincipal principal = (MemberPrincipal) authentication.getPrincipal();
		return new LoginResponse(principal.getMemberId());
	}

}
