/*
작성자: 최용건
작성일: 2026-12-07
설명: 회원가입, 로그인 및 USER/ADMIN 권한 차단 동작 검증
2026-12-09 수정: 비인증 프론트엔드 정적 파일 로드 검증 추가
*/
package com.liontech.reservation;

import com.liontech.reservation.domain.user.Role;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:auth_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"SEED_PASSWORD=test-password"
})
@AutoConfigureMockMvc
@Transactional
class AuthApiTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	// 비밀번호 암호화 및 중복 가입 차단 검증.
	@Test
	void signupIsEncodedAndDuplicateSignupIsRejected() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"new.user@liontech.co.kr","password":"password123",
								"name":"New User","department":"Staff"}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.role").value("USER"));

		User saved = userRepository.findByEmail("new.user@liontech.co.kr").orElseThrow();
		org.junit.jupiter.api.Assertions.assertTrue(passwordEncoder.matches("password123", saved.getPassword()));

		mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"new.user@liontech.co.kr","password":"password123",
								"name":"New User","department":"Staff"}
								"""))
				.andExpect(status().isConflict());
	}

	// 로그인 성공, 잘못된 자격 증명 및 미인증 요청 검증.
	@Test
	void loginReturnsTokenAndUnauthenticatedRequestIs401() throws Exception {
		userRepository.save(new User(
				"user.login@liontech.co.kr",
				passwordEncoder.encode("password123"),
				"Login User",
				"Staff",
				Role.USER));

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"user.login@liontech.co.kr","password":"password123"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty());

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"user.login@liontech.co.kr","password":"wrong-password"}
								"""))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/admin/test"))
				.andExpect(status().isUnauthorized());
	}

	// 로그인 전에도 테스트 프론트엔드와 정적 파일을 불러올 수 있는지 검증.
	@Test
	void frontendAssetsArePublic() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/app.js"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/styles.css"))
				.andExpect(status().isOk());
	}

	// USER의 관리자 접근 차단 및 ADMIN 접근 허용 검증.
	@Test
	void userCannotAccessAdminApiAndAdminCanAccessIt() throws Exception {
		userRepository.save(new User(
				"user.admin-test@liontech.co.kr",
				passwordEncoder.encode("password123"),
				"Normal User",
				"Staff",
				Role.USER));

		String userToken = loginAndGetToken("user.admin-test@liontech.co.kr");
		mockMvc.perform(get("/api/admin/test")
						.header("Authorization", "Bearer " + userToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/users/me")
						.header("Authorization", "Bearer " + userToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("user.admin-test@liontech.co.kr"));

		userRepository.save(new User(
				"admin.test@liontech.co.kr",
				passwordEncoder.encode("password123"),
				"Admin",
				"Administration",
				Role.ADMIN));

		String adminToken = loginAndGetToken("admin.test@liontech.co.kr");
		mockMvc.perform(get("/api/admin/test")
						.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk());
	}

	// 공개 API와 보호 API의 OpenAPI 인증 요구사항 검증.
	@Test
	void openApiDocumentsBearerAuthenticationOnlyForProtectedEndpoints() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
				.andExpect(jsonPath("$.paths['/api/auth/login'].post.security").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/auth/signup'].post.security").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/auth/register'].post.security").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/auth/me'].get.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/users/me'].get.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/admin/test'].get.security[0].bearerAuth").isArray());
	}

	private String loginAndGetToken(String email) throws Exception {
		var response = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String body = response.getResponse().getContentAsString();
		int start = body.indexOf("\"accessToken\":\"") + "\"accessToken\":\"".length();
		int end = body.indexOf("\"", start);
		return body.substring(start, end);
	}
}
