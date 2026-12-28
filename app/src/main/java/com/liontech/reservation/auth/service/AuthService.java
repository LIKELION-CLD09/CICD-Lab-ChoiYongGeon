/*
작성자: 최용건
작성일: 2026-12-07
설명: 회원가입 및 로그인 비즈니스 로직과 중복 가입 검증
2026-12-10 수정: 인증 처리 흐름 주석 보완
*/
package com.liontech.reservation.auth.service;

import com.liontech.reservation.auth.dto.AuthResponse;
import com.liontech.reservation.auth.dto.LoginRequest;
import com.liontech.reservation.auth.dto.SignupRequest;
import com.liontech.reservation.auth.exception.DuplicateEmailException;
import com.liontech.reservation.common.jwt.JwtProvider;
import com.liontech.reservation.domain.user.Role;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtProvider jwtProvider) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtProvider = jwtProvider;
	}

	// 이메일 중복 확인 후 USER 역할로 신규 계정 생성.
	@Transactional
	public AuthResponse signup(SignupRequest request) {
		if (userRepository.existsByEmail(request.email())) {
			throw new DuplicateEmailException(request.email());
		}
		// 신규 가입자는 USER로 생성하고 원문 비밀번호 대신 암호화된 값 저장.
		User user = new User(
				request.email(),
				passwordEncoder.encode(request.password()),
				request.name(),
				request.department(),
				Role.USER);
		userRepository.save(user);
		return AuthResponse.of(jwtProvider.createToken(user.getEmail(), user.getRole()),
				user.getEmail(), user.getName(), user.getRole());
	}

	// BCrypt 비밀번호 검증 및 실패 시 인증 예외 발생.
	@Transactional(readOnly = true)
	public AuthResponse login(LoginRequest request) {
		User user = userRepository.findByEmail(request.email())
				.orElseThrow(() -> new BadCredentialsException("이메일 또는 비밀번호가 올바르지 않습니다."));
		if (!passwordEncoder.matches(request.password(), user.getPassword())) {
			throw new BadCredentialsException("이메일 또는 비밀번호가 올바르지 않습니다.");
		}
		// 비밀번호 검증 성공 후 이메일과 역할을 담은 토큰 발급.
		return AuthResponse.of(jwtProvider.createToken(user.getEmail(), user.getRole()),
				user.getEmail(), user.getName(), user.getRole());
	}
}
