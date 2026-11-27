package com.example.auth.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.auth.global.exception.BusinessException;
import com.example.auth.global.exception.ErrorCode;
import com.example.auth.member.dto.SignupRequest;
import com.example.auth.member.entity.Member;
import com.example.auth.member.repository.MemberRepository;
import com.example.auth.support.IntegrationTestSupport;
import com.example.auth.support.MemberFixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 같은 아이디·이메일로 동시에 가입할 때 1건만 성공해야 한다.
 * <p>
 * 테스트 메서드에 {@code @Transactional} 을 붙이지 않는다. 붙이면 모든 스레드가 커밋되지 않은 상태에서 끝나
 * 실제 동시 가입 상황을 재현하지 못한다.
 */
class SignupConcurrencyTest extends IntegrationTestSupport {

	private static final int THREADS = 10;

	@Autowired
	MemberService memberService;

	@Autowired
	MemberRepository memberRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		MemberFixtures.deleteAll(jdbcTemplate);
	}

	@Test
	void concurrentSignupWithSameUsernameAllowsOnlyOne() throws Exception {
		List<Object> results = runConcurrently(
				i -> new SignupRequest("race_user", "password123", "race" + i + "@example.com", null));

		assertOnlyOneSucceeded(results, ErrorCode.USERNAME_DUPLICATED);
		assertThat(memberRepository.findByUsername("race_user")).isPresent();
	}

	@Test
	void concurrentSignupWithSameEmailAllowsOnlyOne() throws Exception {
		List<Object> results = runConcurrently(
				i -> new SignupRequest("race_user" + i, "password123", "race@example.com", null));

		assertOnlyOneSucceeded(results, ErrorCode.SIGNUP_REJECTED);
	}

	/**
	 * exists 검사를 통과한 뒤 INSERT 가 UNIQUE 제약에 걸리는 경로를 결정적으로 검증한다.
	 * 동시성 테스트는 타이밍에 따라 exists 검사에서 먼저 걸릴 수도 있으므로, 이 경로는 따로 확인한다.
	 */
	@Test
	void uniqueViolationIsTranslatedByConstraintName() {
		memberRepository.saveAndFlush(Member.createLocal("dup_user", "$2a$10$x", "dup@example.com", null));

		DataIntegrityViolationException usernameViolation = violation(
				Member.createLocal("dup_user", "$2a$10$x", "other@example.com", null));
		DataIntegrityViolationException emailViolation = violation(
				Member.createLocal("other_user", "$2a$10$x", "dup@example.com", null));

		assertThat(MemberService.translateDuplicate(usernameViolation))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USERNAME_DUPLICATED));
		assertThat(MemberService.translateDuplicate(emailViolation))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SIGNUP_REJECTED));
	}

	private DataIntegrityViolationException violation(Member duplicate) {
		Throwable[] captured = new Throwable[1];
		assertThatThrownBy(() -> memberRepository.saveAndFlush(duplicate))
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(e -> captured[0] = e);
		return (DataIntegrityViolationException) captured[0];
	}

	/** 모든 스레드가 준비된 뒤 동시에 출발시킨다. 결과는 성공 시 memberId, 실패 시 예외. */
	private List<Object> runConcurrently(IntFunction<SignupRequest> requestFactory) throws Exception {
		ExecutorService executor = Executors.newFixedThreadPool(THREADS);
		CountDownLatch ready = new CountDownLatch(THREADS);
		CountDownLatch start = new CountDownLatch(1);
		try {
			List<Future<Object>> futures = new ArrayList<>();
			for (int i = 0; i < THREADS; i++) {
				SignupRequest request = requestFactory.apply(i);
				futures.add(executor.submit(() -> {
					ready.countDown();
					start.await();
					try {
						return memberService.signup(request);
					}
					catch (RuntimeException e) {
						return e;
					}
				}));
			}
			ready.await();
			start.countDown();
			List<Object> results = new ArrayList<>();
			for (Future<Object> future : futures) {
				results.add(future.get());
			}
			return results;
		}
		finally {
			executor.shutdownNow();
		}
	}

	private static void assertOnlyOneSucceeded(List<Object> results, ErrorCode expectedFailure) {
		assertThat(results).filteredOn(Long.class::isInstance).hasSize(1);
		// 실패는 전부 409 로 처리되는 BusinessException 이어야 한다(500 이 섞이면 안 된다).
		assertThat(results).filteredOn(r -> !(r instanceof Long))
				.hasSize(THREADS - 1)
				.allSatisfy(r -> assertThat(r).isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(expectedFailure)));
	}

}
