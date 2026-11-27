package com.example.auth.member.entity;

public enum MemberStatus {
	ACTIVE,
	// 탈퇴 기능은 범위 외지만, 상태 값이 있으므로 로그인 차단 동작은 Phase 1부터 테스트한다.
	WITHDRAWN
}
