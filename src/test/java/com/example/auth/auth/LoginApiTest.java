package com.example.auth.auth;

import static com.example.auth.support.MemberFixtures.loginJson;
import static com.example.auth.support.MemberFixtures.signupJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth.member.entity.Member;
import com.example.auth.member.entity.Provider;
import com.example.auth.member.repository.MemberRepository;
import com.example.auth.support.IntegrationTestSupport;
import com.example.auth.support.MemberFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class LoginApiTest extends IntegrationTestSupport {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	MemberRepository memberRepository;

	@BeforeEach
	void setUp() throws Exception {
		MemberFixtures.deleteAll(jdbcTemplate);
		mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.content(signupJson("alice_01", "password123", "alice@example.com")))
				.andExpect(status().isCreated());
	}

	@Test
	void loginSucceedsWithCorrectCredentials() throws Exception {
		Long memberId = memberRepository.findByUsername("alice_01").orElseThrow().getId();

		login(loginJson("alice_01", "password123"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.memberId").value(memberId))
				// 인증 응답은 브라우저·프록시에 캐시되면 안 된다(§2.11).
				.andExpect(header().string("Cache-Control", containsString("no-store")))
				.andExpect(header().string("Pragma", "no-cache"));
	}

	@Test
	void loginNormalizesUsername() throws Exception {
		login(loginJson(" ALICE_01 ", "password123")).andExpect(status().isOk());
	}

	/**
	 * 실패 사유가 무엇이든 상태 코드와 응답 본문이 바이트 단위로 같아야 한다.
	 * 하나라도 다르면 그 차이로 "이 아이디는 존재한다"를 알아낼 수 있다.
	 */
	@Test
	void allLoginFailuresReturnIdenticalResponse() throws Exception {
		// 소셜 회원: username 이 없으므로 어떤 아이디로도 일반 로그인할 수 없다.
		memberRepository.saveAndFlush(Member.createSocial(Provider.NAVER, "naver-1", "social@example.com", "social"));
		// 탈퇴 회원: 비밀번호가 맞아도 로그인할 수 없다.
		mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.content(signupJson("gone_user", "password123", "gone@example.com")))
				.andExpect(status().isCreated());
		jdbcTemplate.update("UPDATE member SET status = 'WITHDRAWN' WHERE username = 'gone_user'");

		String wrongPassword = failedBody(loginJson("alice_01", "wrong-password"));
		String unknownUser = failedBody(loginJson("nobody_99", "password123"));
		String socialMember = failedBody(loginJson("social", "password123"));
		String withdrawnMember = failedBody(loginJson("gone_user", "password123"));

		assertThat(wrongPassword)
				.contains("\"code\":\"LOGIN_FAILED\"")
				.isEqualTo(unknownUser)
				.isEqualTo(socialMember)
				.isEqualTo(withdrawnMember);
	}

	@Test
	void passwordLongerThan72BytesReturns400NotServerError() throws Exception {
		// 검증이 없으면 BCrypt 가 IllegalArgumentException 을 던져 500 이 된다.
		login(loginJson("alice_01", "a".repeat(73)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("password"));
		login(loginJson("nobody_99", "a".repeat(73)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void blankCredentialsReturn400() throws Exception {
		login(loginJson("", "")).andExpect(status().isBadRequest());
	}

	private String failedBody(String json) throws Exception {
		MvcResult result = login(json).andExpect(status().isUnauthorized()).andReturn();
		return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
	}

	private ResultActions login(String json) throws Exception {
		return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json));
	}

}
