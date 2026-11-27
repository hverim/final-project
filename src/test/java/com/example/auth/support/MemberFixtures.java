package com.example.auth.support;

import org.springframework.jdbc.core.JdbcTemplate;

/** 테스트 데이터 정리·조작. 컨텍스트(DB)를 테스트끼리 공유하므로 각 테스트 시작 시 회원 테이블을 비운다. */
public final class MemberFixtures {

	private MemberFixtures() {
	}

	public static void deleteAll(JdbcTemplate jdbcTemplate) {
		jdbcTemplate.update("DELETE FROM member");
	}

	public static String signupJson(String username, String password, String email) {
		return """
				{"username":"%s","password":"%s","email":"%s"}
				""".formatted(username, password, email);
	}

	public static String loginJson(String username, String password) {
		return """
				{"username":"%s","password":"%s"}
				""".formatted(username, password);
	}

}
