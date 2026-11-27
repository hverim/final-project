package com.example.auth.member.dto;

/** 아이디 규칙. 가입과 중복 확인이 같은 규칙을 쓰도록 한 곳에 둔다. 정규화(소문자) 후에 적용한다. */
public final class UsernamePolicy {

	public static final String REGEX = "^[a-z0-9_]{4,20}$";
	public static final String MESSAGE = "영문 소문자, 숫자, _ 로 4~20자를 입력해 주세요.";

	private UsernamePolicy() {
	}

}
