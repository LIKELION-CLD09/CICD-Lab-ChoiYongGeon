/*
작성자: 최용건
작성일: 2026-12-07
설명: JWT 생성·검증 및 사용자 정보 추출
2026-12-10 수정: 토큰 서명 키와 만료 기준 설명 추가
*/
package com.liontech.reservation.common.jwt;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import com.liontech.reservation.domain.user.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtProvider {

	private final SecretKey secretKey;
	private final long expirationMillis;

	public JwtProvider(
			@Value("${jwt.secret}") String secret,
			@Value("${jwt.expiration-millis}") long expirationMillis) {
		// 설정된 문자열의 UTF-8 바이트로 HMAC 서명 키 생성.
		this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
		this.expirationMillis = expirationMillis;
	}

	// 사용자와 역할을 토큰에 담은 무상태 인증 구현.
	public String createToken(String email, Role role) {
		Instant now = Instant.now();
		// 발급 시각과 유효 기간을 기준으로 토큰 만료 시각 지정.
		return Jwts.builder()
				.subject(email)
				.claim("role", role.name())
				.issuedAt(Date.from(now))
				.expiration(Date.from(now.plusMillis(expirationMillis)))
				.signWith(secretKey)
				.compact();
	}

	// 토큰 서명과 만료 시각 검증 및 클레임 추출.
	public Claims parseClaims(String token) {
		return Jwts.parser()
				.verifyWith(secretKey)
				.build()
				.parseSignedClaims(token)
				.getPayload();
	}
}
