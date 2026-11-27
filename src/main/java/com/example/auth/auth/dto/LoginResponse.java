package com.example.auth.auth.dto;

/** Phase 1 로그인 응답. Phase 2에서 Access Token 이 추가된다. */
public record LoginResponse(Long memberId) {
}
