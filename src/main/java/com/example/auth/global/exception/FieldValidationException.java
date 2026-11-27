package com.example.auth.global.exception;

/**
 * Bean Validation 으로 표현하기 어려운 입력 검증 실패(예: 정규화 후 재검증).
 * {@code INVALID_INPUT} 400 과 필드 오류 1건으로 응답한다.
 */
public class FieldValidationException extends RuntimeException {

	private final String field;
	private final String reason;

	public FieldValidationException(String field, String reason) {
		super("invalid field: " + field);
		this.field = field;
		this.reason = reason;
	}

	public String getField() {
		return field;
	}

	public String getReason() {
		return reason;
	}

}
