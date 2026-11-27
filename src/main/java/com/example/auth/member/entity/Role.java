package com.example.auth.member.entity;

/** DB 값과 Spring Security 권한 문자열이 같도록 ROLE_ 접두사를 포함한다. */
public enum Role {
	ROLE_USER,
	ROLE_ADMIN
}
