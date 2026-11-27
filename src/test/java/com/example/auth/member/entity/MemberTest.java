package com.example.auth.member.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MemberTest {

	@Test
	void createLocalFillsOnlyLocalColumns() {
		Member member = Member.createLocal("alice", "$2a$10$hash", "alice@example.com", "앨리스");

		assertThat(member.getLoginType()).isEqualTo(LoginType.LOCAL);
		assertThat(member.getUsername()).isEqualTo("alice");
		assertThat(member.getEmail()).isEqualTo("alice@example.com");
		assertThat(member.getProvider()).isNull();
		assertThat(member.getProviderId()).isNull();
		assertThat(member.getProviderEmail()).isNull();
		assertThat(member.getRole()).isEqualTo(Role.ROLE_USER);
		assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
	}

	@Test
	void createLocalRejectsMissingRequiredValues() {
		assertThatThrownBy(() -> Member.createLocal("alice", null, "alice@example.com", null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Member.createLocal(" ", "$2a$10$hash", "alice@example.com", null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Member.createLocal("alice", "$2a$10$hash", null, null))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createSocialFillsOnlySocialColumns() {
		Member member = Member.createSocial(Provider.KAKAO, "12345", "kakao@example.com", "카카오닉");

		assertThat(member.getLoginType()).isEqualTo(LoginType.KAKAO);
		assertThat(member.getProvider()).isEqualTo(Provider.KAKAO);
		assertThat(member.getProviderId()).isEqualTo("12345");
		assertThat(member.getProviderEmail()).isEqualTo("kakao@example.com");
		assertThat(member.getUsername()).isNull();
		assertThat(member.getPassword()).isNull();
		// 소셜 이메일은 LOCAL 전용 email 컬럼(UNIQUE)에 절대 들어가지 않는다.
		assertThat(member.getEmail()).isNull();
	}

	@Test
	void createSocialUsesDefaultNicknameWhenMissing() {
		assertThat(Member.createSocial(Provider.NAVER, "n1", null, null).getNickname()).isEqualTo("네이버사용자");
		assertThat(Member.createSocial(Provider.KAKAO, "k1", "", "  \t ").getNickname()).isEqualTo("카카오사용자");
		assertThat(Member.createSocial(Provider.KAKAO, "k1", "", "").getProviderEmail()).isNull();
	}

	@Test
	void nicknameRemovesControlCharactersAndTruncatesByCodePoint() {
		assertThat(Member.sanitizeNickname("ab\u0000c\nd")).isEqualTo("abcd");

		// 이모지(서로게이트 쌍) 60개 → 50개로 잘리고, 반쪽 문자가 남지 않아야 한다.
		String emojis = "😀".repeat(60);
		String result = Member.sanitizeNickname(emojis);
		assertThat(result.codePointCount(0, result.length())).isEqualTo(50);
		assertThat(result).isEqualTo("😀".repeat(50));
	}

}
