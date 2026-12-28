/*
작성자: 최용건
작성일: 2026-12-07
설명: Bearer JWT 검증 및 요청 인증 컨텍스트 구성
2026-12-10 수정: 토큰 처리와 사용자 권한 조회 흐름 설명 추가
*/
package com.liontech.reservation.common.jwt;

import java.io.IOException;

import com.liontech.reservation.auth.security.CustomUserDetailsService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private final JwtProvider jwtProvider;
	private final CustomUserDetailsService userDetailsService;

	public JwtAuthenticationFilter(JwtProvider jwtProvider, CustomUserDetailsService userDetailsService) {
		this.jwtProvider = jwtProvider;
		this.userDetailsService = userDetailsService;
	}

	// 유효한 Bearer 토큰의 사용자 정보로 Security 인증 설정.
	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String authorization = request.getHeader("Authorization");
		if (authorization != null && authorization.startsWith("Bearer ")) {
			String token = authorization.substring(7);
			try {
				Claims claims = jwtProvider.parseClaims(token);
				String email = claims.getSubject();
				if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
					// 토큰의 이메일로 현재 사용자와 권한을 다시 조회해 인증 정보 구성.
					UserDetails userDetails = userDetailsService.loadUserByUsername(email);
					UsernamePasswordAuthenticationToken authentication =
							new UsernamePasswordAuthenticationToken(
									userDetails, null, userDetails.getAuthorities());
					authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
					SecurityContextHolder.getContext().setAuthentication(authentication);
				}
			// 서명 오류 또는 만료 토큰의 인증 정보 제거.
			} catch (JwtException | IllegalArgumentException ignored) {
				SecurityContextHolder.clearContext();
			}
		}
		// 인증 정보가 없는 요청도 필터 체인을 진행해 경로별 접근 규칙 적용.
		filterChain.doFilter(request, response);
	}
}
