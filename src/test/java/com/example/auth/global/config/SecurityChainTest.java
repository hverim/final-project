package com.example.auth.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** apiChain·webChain 의 접근 정책(§2.5)을 확인한다. */
class SecurityChainTest extends IntegrationTestSupport {

	@Autowired
	MockMvc mockMvc;

	@Test
	void publicStaticPagesAreServed() throws Exception {
		mockMvc.perform(get("/login.html")).andExpect(status().isOk());
		mockMvc.perform(get("/signup.html")).andExpect(status().isOk());
		mockMvc.perform(get("/fail.html")).andExpect(status().isOk());
		mockMvc.perform(get("/js/login.js")).andExpect(status().isOk());
		mockMvc.perform(get("/css/style.css")).andExpect(status().isOk());
	}

	@Test
	void rootRedirectsToLoginPage() throws Exception {
		mockMvc.perform(get("/")).andExpect(status().isFound()).andExpect(redirectedUrl("/login.html"));
	}

	@Test
	void pathsOutsideAllowListAreDenied() throws Exception {
		mockMvc.perform(get("/admin")).andExpect(status().isForbidden());
		mockMvc.perform(get("/application.yml")).andExpect(status().isForbidden());
		// 허용된 경로라도 GET/HEAD 외의 메서드는 거부한다.
		mockMvc.perform(post("/login.html")).andExpect(status().isForbidden());
	}

	@Test
	void protectedApiReturnsJson401WithoutRedirect() throws Exception {
		mockMvc.perform(get("/api/members/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().doesNotExist("Location"))
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(delete("/api/auth/signup"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void apiDoesNotCreateSession() throws Exception {
		mockMvc.perform(get("/api/members/check-username").param("username", "nobody_1"))
				.andExpect(status().isOk())
				.andExpect(header().doesNotExist("Set-Cookie"));
	}

}
