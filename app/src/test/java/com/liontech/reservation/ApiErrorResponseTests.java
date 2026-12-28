/*
작성자: 최용건
작성일: 2026-12-08
설명: 인증, 자원 및 예약 API의 공통 오류 응답 검증
*/
package com.liontech.reservation;

import com.liontech.reservation.common.jwt.JwtProvider;
import com.liontech.reservation.common.exception.ApiExceptionHandler;
import com.liontech.reservation.domain.user.Role;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:api_error_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
		"jwt.expiration-millis=3600000"
})
@AutoConfigureMockMvc
@Transactional
class ApiErrorResponseTests {

	@Autowired private MockMvc mockMvc;
	@Autowired private UserRepository users;
	@Autowired private JwtProvider jwtProvider;

	private String userToken;

	@BeforeEach
	void setUp() {
		User user = users.save(new User("error-user@example.com", "password", "User", "Team", Role.USER));
		userToken = "Bearer " + jwtProvider.createToken(user.getEmail(), user.getRole());
	}

	// 인증 DTO 입력 오류 및 로그인 실패의 공통 응답 검증.
	@Test
	void authValidationAndCredentialErrorsShareFormat() throws Exception {
		assertError(mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"bad\",\"password\":\"\",\"name\":\"\",\"department\":\"\"}")),
				400, "C001");
		assertError(mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"missing@example.com\",\"password\":\"incorrect\"}")),
				401, "A003");
		assertError(mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"error-user@example.com\",\"password\":\"password123\","
						+ "\"name\":\"User\",\"department\":\"Team\"}")), 409, "U002");
	}

	// 비인증 및 관리자 권한 부족은 보안 필터에서도 같은 JSON 형식 반환.
	@Test
	void securityErrorsShareFormat() throws Exception {
		assertError(mockMvc.perform(get("/api/resources")), 401, "A001");
		assertError(mockMvc.perform(get("/api/admin/test").header("Authorization", userToken)), 403, "A004");
	}

	// 잘못된 enum·날짜 및 미존재 자원·예약 식별자 검증.
	@Test
	void invalidFormatsAndMissingIdsAreClientErrors() throws Exception {
		assertError(mockMvc.perform(get("/api/resources").header("Authorization", userToken)
				.param("type", "WRONG")), 400, "C001");
		assertError(mockMvc.perform(get("/api/reservations/me").header("Authorization", userToken)
				.param("fromDate", "not-a-date")), 400, "C001");
		assertError(mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"resourceId\":1,\"startTime\":\"invalid\",\"endTime\":\"invalid\",\"purpose\":\"x\"}")),
				400, "C001");
		assertError(mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"resourceId\":0,\"startTime\":\"2099-01-01T10:00:00\","
						+ "\"endTime\":\"2099-01-01T11:00:00\",\"purpose\":\"\"}")),
				400, "C001");
		assertError(mockMvc.perform(get("/api/resources/{id}", 999999).header("Authorization", userToken)),
				404, "S001");
		assertError(mockMvc.perform(get("/api/reservations/{id}", 999999).header("Authorization", userToken)),
				404, "R001");
		assertError(mockMvc.perform(get("/api/reservations/{id}", "invalid").header("Authorization", userToken)),
				400, "C001");
		assertError(mockMvc.perform(get("/api/nonexistent").header("Authorization", userToken)), 404, "C004");
		assertError(mockMvc.perform(post("/api/auth/login").contentType(MediaType.TEXT_PLAIN).content("invalid")),
				415, "C005");
		assertError(mockMvc.perform(get("/api/resources").header("Authorization", userToken)
				.accept(MediaType.APPLICATION_XML)), 406, "C006");
	}

	@Test
	void methodNotAllowedKeepsAllowHeaderAndCommonFormat() throws Exception {
		ResultActions result = mockMvc.perform(patch("/api/resources").header("Authorization", userToken));
		assertError(result, 405, "C002");
		result.andExpect(header().string("Allow", org.hamcrest.Matchers.containsString("GET")));
	}

	// 예상하지 못한 오류의 내부 메시지 노출 방지.
	@Test
	void unexpectedErrorsUseGenericServerResponse() {
		var response = new ApiExceptionHandler().handleUnexpected(new IllegalStateException("internal detail"));
		assertEquals(500, response.getStatusCode().value());
		assertEquals("C003", response.getBody().code());
		assertEquals("서버 내부 오류가 발생했습니다.", response.getBody().message());
	}

	private void assertError(ResultActions result, int statusCode, String code) throws Exception {
		result.andExpect(status().is(statusCode))
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.status").value(statusCode))
				.andExpect(jsonPath("$.code").value(code))
				.andExpect(jsonPath("$.message").isNotEmpty())
				.andExpect(jsonPath("$.data").value(nullValue()))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}
}
