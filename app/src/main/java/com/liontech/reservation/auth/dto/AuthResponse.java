/*
작성자: 최용건
작성일: 2026-12-07
설명: 인증 성공 응답과 액세스 토큰 정보 제공
*/
package com.liontech.reservation.auth.dto;

import com.liontech.reservation.domain.user.Role;

// 이후 요청의 Authorization 헤더에 사용할 토큰 및 사용자 정보.
public record AuthResponse(
		String accessToken,
		String tokenType,
		String email,
		String name,
		Role role) {

	public static AuthResponse of(String accessToken, String email, String name, Role role) {
		return new AuthResponse(accessToken, "Bearer", email, name, role);
	}
}
