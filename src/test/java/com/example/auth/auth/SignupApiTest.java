package com.example.auth.auth;

import static com.example.auth.support.MemberFixtures.signupJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth.member.entity.Member;
import com.example.auth.member.repository.MemberRepository;
import com.example.auth.support.IntegrationTestSupport;
import com.example.auth.support.MemberFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

class SignupApiTest extends IntegrationTestSupport {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	MemberRepository memberRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void setUp() {
		MemberFixtures.deleteAll(jdbcTemplate);
	}

	@Test
	void signupSucceedsAndStoresBcryptHash() throws Exception {
		signup(signupJson("alice_01", "password123", "alice@example.com"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.memberId").isNumber());

		Member saved = memberRepository.findByUsername("alice_01").orElseThrow();
		assertThat(saved.getPassword())
				.isNotEqualTo("password123")
				.matches("^\\$2[aby]\\$10\\$.{53}$");
		assertThat(passwordEncoder.matches("password123", saved.getPassword())).isTrue();
		assertThat(saved.getCreatedAt()).isNotNull();
	}

	@Test
	void usernameAndEmailAreNormalizedToLowerCase() throws Exception {
		signup(signupJson("  Alice_01 ", "password123", " Alice@Example.COM "))
				.andExpect(status().isCreated());

		Member saved = memberRepository.findByUsername("alice_01").orElseThrow();
		assertThat(saved.getEmail()).isEqualTo("alice@example.com");
	}

	@Test
	void duplicateUsernameReturnsFieldSpecificConflict() throws Exception {
		signup(signupJson("alice_01", "password123", "alice@example.com")).andExpect(status().isCreated());

		// 대소문자만 다른 아이디도 같은 아이디로 취급한다.
		signup(signupJson("ALICE_01", "password123", "other@example.com"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("USERNAME_DUPLICATED"));
	}

	@Test
	void duplicateEmailReturnsGenericConflict() throws Exception {
		signup(signupJson("alice_01", "password123", "alice@example.com")).andExpect(status().isCreated());

		signup(signupJson("bob_0001", "password123", "ALICE@example.com"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SIGNUP_REJECTED"))
				.andExpect(jsonPath("$.message").value("입력한 정보로 가입할 수 없습니다."));
	}

	@Test
	void socialProviderEmailDoesNotBlockLocalSignup() throws Exception {
		// 소셜 이메일(provider_email)은 중복 검사 대상이 아니다(§2.7 정책 2).
		memberRepository.saveAndFlush(
				Member.createSocial(com.example.auth.member.entity.Provider.KAKAO, "k-1", "alice@example.com", null));

		signup(signupJson("alice_01", "password123", "alice@example.com")).andExpect(status().isCreated());
	}

	@Test
	void invalidInputReturnsFieldErrorsWithoutEchoingValues() throws Exception {
		signup(signupJson("ab", "short", "not-an-email"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.errors", hasSize(3)))
				.andExpect(jsonPath("$.errors[0].field").value("email"))
				.andExpect(jsonPath("$.errors[1].field").value("password"))
				.andExpect(jsonPath("$.errors[2].field").value("username"))
				.andExpect(jsonPath("$.errors[*].rejectedValue").doesNotExist());
	}

	@Test
	void passwordLongerThan72BytesIsRejectedWith400() throws Exception {
		// 한글 25자 = 75바이트. 글자 수 기준이면 통과하지만 BCrypt 한도(72바이트)를 넘는다.
		signup(signupJson("alice_01", "가".repeat(25), "alice@example.com"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("password"));
	}

	@Test
	void malformedJsonReturns400() throws Exception {
		signup("{\"username\":")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void checkUsernameReportsAvailability() throws Exception {
		signup(signupJson("alice_01", "password123", "alice@example.com")).andExpect(status().isCreated());

		mockMvc.perform(get("/api/members/check-username").param("username", "Alice_01"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(false));
		mockMvc.perform(get("/api/members/check-username").param("username", "bob_0001"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(true));
	}

	@Test
	void checkUsernameRejectsInvalidFormat() throws Exception {
		mockMvc.perform(get("/api/members/check-username").param("username", "a!"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("username"));
		mockMvc.perform(get("/api/members/check-username"))
				.andExpect(status().isBadRequest());
	}

	private ResultActions signup(String json) throws Exception {
		return mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(json));
	}

}
