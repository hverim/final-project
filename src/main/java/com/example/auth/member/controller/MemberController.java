package com.example.auth.member.controller;

import com.example.auth.global.exception.FieldValidationException;
import com.example.auth.global.validation.InputNormalizer;
import com.example.auth.member.dto.UsernameAvailabilityResponse;
import com.example.auth.member.dto.UsernamePolicy;
import com.example.auth.member.service.MemberService;
import java.util.regex.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
public class MemberController {

	private static final Pattern USERNAME_PATTERN = Pattern.compile(UsernamePolicy.REGEX);

	private final MemberService memberService;

	public MemberController(MemberService memberService) {
		this.memberService = memberService;
	}

	/**
	 * 아이디 사용 가능 여부. 결정 5에 따라 아이디 중복은 공개 정보로 취급한다.
	 * 대량 조회(아이디 수집) 방지용 IP rate limit 은 Phase 4에서 추가한다.
	 * 가입과 같은 규칙이 되도록, 정규화(소문자)한 값에 가입과 같은 패턴을 적용한다.
	 */
	@GetMapping("/check-username")
	public UsernameAvailabilityResponse checkUsername(@RequestParam String username) {
		String normalized = InputNormalizer.identifier(username);
		if (!USERNAME_PATTERN.matcher(normalized).matches()) {
			throw new FieldValidationException("username", UsernamePolicy.MESSAGE);
		}
		return new UsernameAvailabilityResponse(memberService.isUsernameAvailable(normalized));
	}

}
