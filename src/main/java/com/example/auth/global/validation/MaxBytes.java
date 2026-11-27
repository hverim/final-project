package com.example.auth.global.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 문자열의 UTF-8 바이트 길이 상한.
 * <p>
 * BCrypt 는 입력의 앞 72바이트만 사용하고, Spring Security 6.3+ 의 BCryptPasswordEncoder 는 72바이트를 넘는 입력에
 * 예외를 던진다. {@code @Size} 는 글자 수를 세므로 한글(3바이트) 비밀번호를 막지 못해 바이트 기준 검증이 따로 필요하다.
 * null 은 통과시킨다(필수 여부는 {@code @NotNull} 이 담당).
 */
@Documented
@Constraint(validatedBy = MaxBytesValidator.class)
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxBytes {

	int value();

	String message() default "최대 {value}바이트까지 입력할 수 있습니다.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
