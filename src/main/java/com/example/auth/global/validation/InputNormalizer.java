package com.example.auth.global.validation;

import java.util.Locale;

/**
 * 요청 DTO 에서 공통으로 쓰는 입력 정규화.
 * 검증보다 먼저 실행되어(레코드 compact 생성자), 검증과 저장·조회가 모두 같은 형태의 값을 보게 한다.
 */
public final class InputNormalizer {

	private InputNormalizer() {
	}

	/** 아이디·이메일: 앞뒤 공백 제거 + 소문자. "Alice" 와 "alice" 를 같은 계정으로 취급한다. */
	public static String identifier(String value) {
		return value == null ? null : value.strip().toLowerCase(Locale.ROOT);
	}

	/** 선택 입력 텍스트: 앞뒤 공백 제거, 비어 있으면 null. */
	public static String optionalText(String value) {
		if (value == null) {
			return null;
		}
		String stripped = value.strip();
		return stripped.isEmpty() ? null : stripped;
	}

}
