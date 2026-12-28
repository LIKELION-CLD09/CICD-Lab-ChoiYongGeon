/*
작성자: 최용건
작성일: 2026-12-07
설명: ADMIN 권한 전용 API 접근 기준 검증
*/
package com.liontech.reservation.auth.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {

	// 일반 사용자 접근에 대한 보안 설정의 403 차단.
	@GetMapping("/test")
	public Map<String, String> test() {
		return Map.of("message", "ADMIN access granted");
	}
}
