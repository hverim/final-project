package com.example.auth.global.exception;

import java.util.List;

/**
 * 모든 API 오류 응답의 공통 형식.
 * <pre>
 * { "code": "INVALID_INPUT", "message": "...", "errors": [ { "field": "username", "reason": "..." } ] }
 * </pre>
 * 사용자가 입력한 값(rejectedValue)은 되돌려 보내지 않는다(비밀번호가 응답·로그에 남는 것을 막기 위해).
 */
public record ErrorResponse(String code, String message, List<FieldError> errors) {

	public record FieldError(String field, String reason) {
	}

	public static ErrorResponse of(ErrorCode errorCode) {
		return new ErrorResponse(errorCode.name(), errorCode.message(), List.of());
	}

	public static ErrorResponse of(ErrorCode errorCode, List<FieldError> errors) {
		return new ErrorResponse(errorCode.name(), errorCode.message(), List.copyOf(errors));
	}

}
