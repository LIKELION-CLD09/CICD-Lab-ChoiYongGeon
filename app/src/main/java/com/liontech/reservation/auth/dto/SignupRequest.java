/*
작성자: 최용건
작성일: 2026-12-07
설명: 회원가입 요청 데이터의 전달 및 검증
*/
package com.liontech.reservation.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 회원가입 사용자 정보와 입력 검증 규칙.
public record SignupRequest(
		@Email @NotBlank @Size(max = 100) String email,
		@NotBlank @Size(min = 8, max = 72) String password,
		@NotBlank @Size(max = 50) String name,
		@NotBlank @Size(max = 50) String department) {
}
