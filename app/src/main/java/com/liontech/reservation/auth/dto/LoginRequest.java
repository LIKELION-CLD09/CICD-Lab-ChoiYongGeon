/*
작성자: 최용건
작성일: 2026-12-07
설명: 로그인 요청 데이터의 전달 및 검증
*/
package com.liontech.reservation.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

// 로그인에 필요한 이메일과 비밀번호.
public record LoginRequest(
		@Email @NotBlank String email,
		@NotBlank String password) {
}
