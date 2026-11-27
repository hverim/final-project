package com.example.auth.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * 통합 테스트 공통 부모 클래스.
 * 모든 통합 테스트가 같은 설정을 쓰면 Spring 테스트 컨텍스트(와 컨테이너)가 재사용되어 테스트가 빨라진다.
 * 그래서 테스트별로 설정을 바꾸는 애너테이션(@MockitoBean 등)은 되도록 쓰지 않는다.
 * test 프로파일을 사용해 로컬 .env 를 읽지 않도록 한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestSupport {
}
