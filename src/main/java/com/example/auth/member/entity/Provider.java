package com.example.auth.member.entity;

/** 소셜 로그인 제공자. 닉네임을 받지 못했을 때 쓸 기본 닉네임을 함께 가진다. */
public enum Provider {

	NAVER(LoginType.NAVER, "네이버사용자"),
	KAKAO(LoginType.KAKAO, "카카오사용자");

	private final LoginType loginType;
	private final String defaultNickname;

	Provider(LoginType loginType, String defaultNickname) {
		this.loginType = loginType;
		this.defaultNickname = defaultNickname;
	}

	public LoginType loginType() {
		return loginType;
	}

	public String defaultNickname() {
		return defaultNickname;
	}

}
