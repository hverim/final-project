package com.example.auth;

import com.example.auth.support.TestcontainersConfiguration;
import org.springframework.boot.SpringApplication;

public class TestAuthApplication {

	public static void main(String[] args) {
		SpringApplication.from(AuthApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
