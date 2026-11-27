package com.example.auth.member.repository;

import com.example.auth.member.entity.Member;
import com.example.auth.member.entity.Provider;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, Long> {

	Optional<Member> findByUsername(String username);

	boolean existsByUsername(String username);

	/** LOCAL 회원 이메일 중복 검사 전용. 소셜 회원의 provider_email 은 검사 대상이 아니다. */
	boolean existsByEmail(String email);

	/** 소셜 회원 식별(Phase 5). */
	Optional<Member> findByProviderAndProviderId(Provider provider, String providerId);

}
