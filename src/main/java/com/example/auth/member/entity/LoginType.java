package com.example.auth.member.entity;

/** 회원이 어떤 방식으로 가입했는지. DB CHECK 제약 ck_member_login_type 과 값이 같아야 한다. */
public enum LoginType {
	LOCAL,
	NAVER,
	KAKAO
}
