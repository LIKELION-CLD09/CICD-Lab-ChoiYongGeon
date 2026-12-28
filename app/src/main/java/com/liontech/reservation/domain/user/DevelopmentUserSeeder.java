/*
작성자: 최용건
작성일: 2026-12-04
설명: 사용자 정보, 권한, 저장소 및 개발용 시드 계정 관리
2026-12-07 수정: 공통 PasswordEncoder 주입 및 시드 계정 비밀번호 암호화
*/
package com.liontech.reservation.domain.user;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DevelopmentUserSeeder implements ApplicationRunner {

	private final UserRepository userRepository;
	private final String password;
	private final PasswordEncoder passwordEncoder;

	public DevelopmentUserSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder,
			@Value("${SEED_PASSWORD}") String password) {
		// BCrypt 입력 제한의 문자 수가 아닌 UTF-8 바이트 수 기준 검사.
		if (password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new IllegalArgumentException("SEED_PASSWORD must be non-blank and at most 72 UTF-8 bytes");
		}
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.password = password;
	}

	// 개발용 관리자 및 일반 사용자 계정 생성.
	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		String encodedPassword = passwordEncoder.encode(password);
		List<User> users = List.of(
				new User("admin@liontech.co.kr", encodedPassword, "Admin", "Administration", Role.ADMIN),
				new User("user1@liontech.co.kr", encodedPassword, "User 1", "Staff", Role.USER),
				new User("user2@liontech.co.kr", encodedPassword, "User 2", "Staff", Role.USER));
		for (User user : users) {
			// 반복 실행 시 기존 계정 비밀번호와 정보 보존.
			if (!userRepository.existsByEmail(user.getEmail())) {
				userRepository.save(user);
			}
		}
	}
}
