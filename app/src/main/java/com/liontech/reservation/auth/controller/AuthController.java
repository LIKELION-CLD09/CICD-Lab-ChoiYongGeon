/*
작성자: 최용건
작성일: 2026-12-07
설명: 회원가입 및 로그인 HTTP API 제공
*/
package com.liontech.reservation.auth.controller;

import com.liontech.reservation.auth.dto.AuthResponse;
import com.liontech.reservation.auth.dto.LoginRequest;
import com.liontech.reservation.auth.dto.SignupRequest;
import com.liontech.reservation.auth.security.CustomUserDetails;
import com.liontech.reservation.auth.service.AuthService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	// signup과 register 별칭을 통한 신규 USER 계정 생성.
	@PostMapping({"/signup", "/register"})
	@ResponseStatus(HttpStatus.CREATED)
	public AuthResponse signup(@Valid @RequestBody SignupRequest request) {
		return authService.signup(request);
	}

	// 로그인 성공 시 액세스 토큰 발급.
	@PostMapping("/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest request) {
		return authService.login(request);
	}

	// 인증된 사용자의 기본 정보 조회.
	@GetMapping("/me")
	@SecurityRequirement(name = "bearerAuth")
	public AuthResponse me(@AuthenticationPrincipal CustomUserDetails userDetails) {
		var user = userDetails.getUser();
		return new AuthResponse(null, "Bearer", user.getEmail(), user.getName(), user.getRole());
	}
}
