package com.example.auth.global.exception;

import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 컨트롤러에서 발생한 예외를 {@link ErrorResponse} 로 변환한다.
 * 필터 단계(Spring Security)의 401/403 은 {@code JsonAuthenticationEntryPoint}, {@code JsonAccessDeniedHandler} 가 담당한다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(BusinessException.class)
	ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
		return toResponse(e.getErrorCode());
	}

	/** {@code @RequestBody} 검증 실패. 필드별 오류를 필드명 순으로 정렬해 돌려준다. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ErrorResponse> handleBodyValidation(MethodArgumentNotValidException e) {
		List<ErrorResponse.FieldError> errors = e.getBindingResult().getFieldErrors().stream()
				.map(fe -> new ErrorResponse.FieldError(fe.getField(), fe.getDefaultMessage()))
				.sorted(Comparator.comparing(ErrorResponse.FieldError::field))
				.toList();
		return toResponse(ErrorCode.INVALID_INPUT, errors);
	}

	/** {@code @RequestParam} 등 메서드 파라미터 검증 실패. */
	@ExceptionHandler(HandlerMethodValidationException.class)
	ResponseEntity<ErrorResponse> handleParameterValidation(HandlerMethodValidationException e) {
		List<ErrorResponse.FieldError> errors = e.getParameterValidationResults().stream()
				.flatMap(result -> result.getResolvableErrors().stream()
						.map(error -> new ErrorResponse.FieldError(fieldName(result.getMethodParameter().getParameterName(), error),
								error.getDefaultMessage())))
				.toList();
		return toResponse(ErrorCode.INVALID_INPUT, errors);
	}

	@ExceptionHandler(FieldValidationException.class)
	ResponseEntity<ErrorResponse> handleFieldValidation(FieldValidationException e) {
		return toResponse(ErrorCode.INVALID_INPUT, List.of(new ErrorResponse.FieldError(e.getField(), e.getReason())));
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException e) {
		return toResponse(ErrorCode.INVALID_INPUT,
				List.of(new ErrorResponse.FieldError(e.getParameterName(), "필수 값입니다.")));
	}

	/** JSON 문법 오류, 타입 불일치. 파싱 오류 메시지에는 입력값이 들어 있으므로 응답에 넣지 않는다. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException e) {
		return toResponse(ErrorCode.INVALID_INPUT);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
		return toResponse(ErrorCode.METHOD_NOT_ALLOWED);
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
		return toResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException e) {
		return toResponse(ErrorCode.NOT_FOUND);
	}

	/**
	 * 인증 중 시스템 오류(DB 장애 등). {@link AuthenticationException} 의 하위 타입이지만
	 * 로그인 실패(401)로 위장하면 장애를 숨기게 되므로 500 으로 응답한다.
	 */
	@ExceptionHandler(InternalAuthenticationServiceException.class)
	ResponseEntity<ErrorResponse> handleInternalAuthentication(InternalAuthenticationServiceException e) {
		log.error("authentication system error", e);
		return toResponse(ErrorCode.INTERNAL_ERROR);
	}

	/**
	 * 로그인 실패. 없는 아이디, 틀린 비밀번호, 소셜 회원, 탈퇴 회원을 구분하지 않고 같은 응답을 준다.
	 * 로그에도 아이디를 남기지 않고 실패 유형만 남긴다.
	 */
	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException e) {
		log.info("login failed: type={}", e.getClass().getSimpleName());
		return toResponse(ErrorCode.LOGIN_FAILED);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
		log.error("unexpected error", e);
		return toResponse(ErrorCode.INTERNAL_ERROR);
	}

	private static String fieldName(String parameterName, MessageSourceResolvable error) {
		if (error instanceof FieldError fieldError) {
			return fieldError.getField();
		}
		return parameterName;
	}

	private static ResponseEntity<ErrorResponse> toResponse(ErrorCode errorCode) {
		return ResponseEntity.status(errorCode.status()).body(ErrorResponse.of(errorCode));
	}

	private static ResponseEntity<ErrorResponse> toResponse(ErrorCode errorCode, List<ErrorResponse.FieldError> errors) {
		return ResponseEntity.status(errorCode.status()).body(ErrorResponse.of(errorCode, errors));
	}

}
