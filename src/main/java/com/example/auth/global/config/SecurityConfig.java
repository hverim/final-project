package com.example.auth.global.config;

import com.example.auth.global.security.CustomUserDetailsService;
import com.example.auth.global.security.JsonAccessDeniedHandler;
import com.example.auth.global.security.JsonAuthenticationEntryPoint;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 보안 필터 체인 구성(계획서 §2.5).
 * <ul>
 *   <li>{@code @Order(1)} oauth2Chain — Phase 5에서 추가</li>
 *   <li>{@code @Order(2)} apiChain — {@code /api/**}, JSON 응답, 세션 없음</li>
 *   <li>{@code @Order(3)} webChain — 그 외 전부, 허용 목록의 정적 리소스 GET/HEAD 만 허용</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	/** webChain 이 허용하는 정적 리소스. 목록에 없는 경로는 전부 거부한다. */
	private static final String[] PUBLIC_WEB_PATHS = {
			"/", "/login.html", "/signup.html", "/fail.html", "/css/**", "/js/**", "/favicon.ico", "/error"
	};

	@Bean
	@Order(2)
	SecurityFilterChain apiChain(HttpSecurity http, JsonAuthenticationEntryPoint entryPoint,
			JsonAccessDeniedHandler accessDeniedHandler) throws Exception {
		http
				.securityMatcher("/api/**")
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/members/check-username").permitAll()
						.anyRequest().authenticated())
				// Spring CSRF 토큰 대신 Phase 3의 OriginCheckFilter(Origin 정확 일치 + X-Requested-With)로 방어한다(§2.6).
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.requestCache(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint(entryPoint)
						.accessDeniedHandler(accessDeniedHandler));
		return http.build();
	}

	@Bean
	@Order(3)
	SecurityFilterChain webChain(HttpSecurity http) throws Exception {
		http
				.authorizeHttpRequests(auth -> auth
						// 컨트롤러 예외가 /error 로 전달(ERROR dispatch)될 때 원래 요청의 메서드(POST 등)가 유지되므로 별도로 허용한다.
						.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
						.requestMatchers(HttpMethod.GET, PUBLIC_WEB_PATHS).permitAll()
						.requestMatchers(HttpMethod.HEAD, PUBLIC_WEB_PATHS).permitAll()
						.anyRequest().denyAll())
				// 이 체인은 GET/HEAD 만 허용하므로 CSRF 대상 요청이 없다.
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.requestCache(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable);
		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		// 기본 strength 10. 로그인 1회 비교에 약 50~100ms 가 걸려 무차별 대입 비용을 높인다.
		return new BCryptPasswordEncoder();
	}

	/**
	 * 로그인 API 가 직접 호출하는 AuthenticationManager.
	 * 이 빈이 있으면 Spring Boot 의 기본 InMemory 사용자(콘솔에 임시 비밀번호 출력)가 만들어지지 않는다.
	 */
	@Bean
	AuthenticationManager authenticationManager(CustomUserDetailsService userDetailsService,
			PasswordEncoder passwordEncoder) {
		// Security 7 부터 UserDetailsService 는 생성자로만 받는다.
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
		provider.setPasswordEncoder(passwordEncoder);
		// 기본값(hideUserNotFoundExceptions=true): 없는 사용자도 BadCredentialsException 으로 바꿔 던진다.
		return new ProviderManager(provider);
	}

}
