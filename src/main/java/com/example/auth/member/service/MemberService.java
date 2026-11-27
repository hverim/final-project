package com.example.auth.member.service;

import com.example.auth.global.exception.BusinessException;
import com.example.auth.global.exception.ErrorCode;
import com.example.auth.member.dto.SignupRequest;
import com.example.auth.member.entity.Member;
import com.example.auth.member.repository.MemberRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberService {

	static final String USERNAME_CONSTRAINT = "uk_member_username";
	static final String EMAIL_CONSTRAINT = "uk_member_email";

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;

	public MemberService(MemberRepository memberRepository, PasswordEncoder passwordEncoder) {
		this.memberRepository = memberRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * 일반 회원가입.
	 * <p>
	 * 중복 방지는 두 단계로 한다.
	 * <ol>
	 *   <li>먼저 exists 조회로 빠르게 거절한다(대부분의 중복은 여기서 걸린다).</li>
	 *   <li>조회와 저장 사이에 같은 값이 동시에 가입되는 경쟁 상황은 DB UNIQUE 제약이 막는다.
	 *       {@code saveAndFlush} 로 INSERT 를 즉시 실행해 위반을 이 메서드 안에서 받아 409 로 바꾼다.</li>
	 * </ol>
	 * BCrypt 해시는 비용이 크므로 중복 검사를 통과한 뒤에만 계산한다.
	 */
	@Transactional
	public Long signup(SignupRequest request) {
		if (memberRepository.existsByUsername(request.username())) {
			throw new BusinessException(ErrorCode.USERNAME_DUPLICATED);
		}
		if (memberRepository.existsByEmail(request.email())) {
			throw new BusinessException(ErrorCode.SIGNUP_REJECTED);
		}

		Member member = Member.createLocal(request.username(), passwordEncoder.encode(request.password()),
				request.email(), request.nickname());
		try {
			return memberRepository.saveAndFlush(member).getId();
		}
		catch (DataIntegrityViolationException e) {
			throw translateDuplicate(e);
		}
	}

	@Transactional(readOnly = true)
	public boolean isUsernameAvailable(String username) {
		return !memberRepository.existsByUsername(username);
	}

	/**
	 * UNIQUE 위반을 어떤 제약인지에 따라 오류 코드로 바꾼다.
	 * MySQL 메시지 예: {@code Duplicate entry 'alice' for key 'member.uk_member_username'}.
	 * 알 수 없는 제약 위반은 프로그램 버그이므로 그대로 던져 500 으로 처리한다.
	 */
	static RuntimeException translateDuplicate(DataIntegrityViolationException e) {
		String message = String.valueOf(e.getMostSpecificCause().getMessage());
		if (message.contains(USERNAME_CONSTRAINT)) {
			return new BusinessException(ErrorCode.USERNAME_DUPLICATED, e);
		}
		if (message.contains(EMAIL_CONSTRAINT)) {
			return new BusinessException(ErrorCode.SIGNUP_REJECTED, e);
		}
		return e;
	}

}
