/*
작성자: 최용건
작성일: 2026-12-07
설명: 인증된 사용자 기본 프로필 조회 API 제공
*/
package com.liontech.reservation.auth.controller;

import com.liontech.reservation.auth.dto.AuthResponse;
import com.liontech.reservation.auth.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

	// JWT 인증 사용자 엔티티의 응답용 계정 정보 변환.
	@GetMapping("/me")
	public AuthResponse me(@AuthenticationPrincipal CustomUserDetails userDetails) {
		var user = userDetails.getUser();
		return new AuthResponse(null, "Bearer", user.getEmail(), user.getName(), user.getRole());
	}
}
