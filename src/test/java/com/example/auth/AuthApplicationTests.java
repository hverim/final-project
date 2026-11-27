package com.example.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.auth.support.IntegrationTestSupport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

class AuthApplicationTests extends IntegrationTestSupport {

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	StringRedisTemplate redisTemplate;

	@Test
	void contextLoads() {
	}

	@Test
	void flywayCreatesMemberTable() {
		Integer applied = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' AND success = 1", Integer.class);
		List<String> columns = jdbcTemplate.queryForList(
				"SELECT column_name FROM information_schema.columns "
						+ "WHERE table_schema = DATABASE() AND table_name = 'member'",
				String.class);

		assertThat(applied).isEqualTo(1);
		assertThat(columns).contains("username", "password", "email", "provider", "provider_id",
				"provider_email", "login_type", "role", "status");
	}

	@Test
	void memberTableRejectsInconsistentIdentity() {
		// LOCAL 회원인데 password 가 없으면 CHECK 제약 위반이어야 한다.
		// MySQL CHECK 위반(error 3819)은 Spring 기본 오류 코드 매핑에 없어 UncategorizedSQLException 으로 변환되므로
		// 상위 타입 DataAccessException 과 제약 이름으로 검증한다.
		String sql = "INSERT INTO member (username, password, email, login_type, created_at, updated_at) "
				+ "VALUES ('tester', NULL, 'tester@example.com', 'LOCAL', NOW(6), NOW(6))";

		assertThatThrownBy(() -> jdbcTemplate.update(sql))
				.isInstanceOf(DataAccessException.class)
				.hasMessageContaining("ck_member_identity");
	}

	@Test
	void redisIsReachable() {
		redisTemplate.opsForValue().set("p0:ping", "pong");

		assertThat(redisTemplate.opsForValue().get("p0:ping")).isEqualTo("pong");
		redisTemplate.delete("p0:ping");
	}

}
