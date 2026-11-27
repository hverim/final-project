package com.example.auth.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 클라이언트에 노출하는 오류 코드.
 * message 는 사용자에게 보여줄 수 있는 문장만 쓴다. 내부 원인(SQL, 예외 메시지)은 절대 넣지 않는다.
 */
public enum ErrorCode {

	// 400
	INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),

	// 401
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
	// 없는 아이디, 틀린 비밀번호, 소셜 회원, 탈퇴 회원 모두 이 코드 하나로 응답한다(계정 존재 여부 노출 방지).
	LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),

	// 403
	FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

	// 404, 405, 415
	NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
	UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 콘텐츠 형식입니다."),

	// 409
	// 결정 5: 아이디 중복은 필드별로 알려준다(아이디는 check-username 으로 어차피 확인 가능).
	USERNAME_DUPLICATED(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
	// 결정 5: 이메일 중복은 사유를 밝히지 않는 단일 메시지로 응답한다(이메일 가입 여부 노출 방지).
	SIGNUP_REJECTED(HttpStatus.CONFLICT, "입력한 정보로 가입할 수 없습니다."),

	// 500
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	public HttpStatus status() {
		return status;
	}

	public String message() {
		return message;
	}

}
