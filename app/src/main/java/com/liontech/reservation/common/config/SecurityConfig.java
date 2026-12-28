/*
작성자: 최용건
작성일: 2026-12-07
설명: 인증 엔드포인트 공개 범위 및 ROLE 기반 관리자 접근 규칙 설정
2026-12-08 수정: 인증·인가 오류에 공통 JSON 응답 적용
2026-12-09 수정: 로컬 프론트엔드 테스트 페이지와 정적 파일 공개
2026-12-14 추가: 무중단 배포 헬스체크용 /health 경로 공개
*/
package com.liontech.reservation.common.config;

import java.io.IOException;

import com.liontech.reservation.common.jwt.JwtAuthenticationFilter;
import com.liontech.reservation.common.exception.ApiErrorResponse;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class SecurityConfig {

	private final JwtAuthenticationFilter jwtAuthenticationFilter;
	private final ObjectMapper objectMapper;

	public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, ObjectMapper objectMapper) {
		this.jwtAuthenticationFilter = jwtAuthenticationFilter;
		this.objectMapper = objectMapper;
	}

	// 회원 및 개발용 시드 계정의 공통 비밀번호 인코더.
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	// 무상태 JWT 인증, 공개 경로 및 관리자 접근 제한 구성.
	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(authorize -> authorize
						// 헬스체크(/health), 인증, Swagger 및 정적 리소스 비인증 접근 허용
						.requestMatchers("/health", "/api/auth/signup", "/api/auth/register", "/api/auth/login",
								"/swagger-ui/**", "/v3/api-docs/**", "/", "/index.html", "/app.js", "/styles.css")
						.permitAll()
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.anyRequest().authenticated())
				.exceptionHandling(exception -> exception
						.authenticationEntryPoint(this::writeUnauthorized)
						.accessDeniedHandler(this::writeForbidden))
				.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}

	// 인증 및 권한 오류에 대한 JSON 응답 구성.
	private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response,
			org.springframework.security.core.AuthenticationException exception) throws IOException {
		writeError(response, HttpStatus.UNAUTHORIZED, "A001", "인증이 필요합니다.");
	}

	private void writeForbidden(HttpServletRequest request, HttpServletResponse response,
			org.springframework.security.access.AccessDeniedException exception) throws IOException {
		writeError(response, HttpStatus.FORBIDDEN, "A004", "접근 권한이 없습니다.");
	}

	private void writeError(HttpServletResponse response, HttpStatus status, String code, String message) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		objectMapper.writeValue(response.getWriter(), ApiErrorResponse.of(status, code, message));
	}
}
