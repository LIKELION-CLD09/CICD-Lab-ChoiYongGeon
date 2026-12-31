/*
작성자: 최용건
작성일: 2026-12-14
설명: /health 엔드포인트 비인증 접근 및 버전·슬롯 응답 검증 테스트
2026-12-15 추가: app.health.healthy=false 시 503 Service Unavailable 및 DOWN 응답 검증 추가
2026-12-28 추가: CI 파이프라인 실패 차단 검증용 헬스체크 테스트 추가
2026-12-31 추가: /health 응답의 자동 배포 시연 message 필드 검증 추가
*/
package com.liontech.reservation;

import com.liontech.reservation.common.controller.HealthController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 테스트용 인메모리 H2 DB 및 버전·슬롯 속성 설정
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:health_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"app.version=v1-test",
		"app.slot=blue"
})
@AutoConfigureMockMvc
@Transactional
class HealthControllerTests {

	// HTTP 요청 시뮬레이션용 MockMvc 주입
	@Autowired
	private MockMvc mockMvc;

	// 인증 없이 /health 조회 시 상태·버전·슬롯·호스트명 및 헤더 반환 검증
	@Test
	void healthEndpointReturnsVersionAndSlotWithoutAuth() throws Exception {
		// 비인증 GET /health 요청 수행 및 응답 상태·헤더·JSON 필드 검증
		mockMvc.perform(get("/health"))
				.andExpect(status().isOk())
				.andExpect(header().string("X-App-Version", "v1-test"))
				.andExpect(header().string("X-App-Slot", "blue"))
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.version").value("v1-test"))
				.andExpect(jsonPath("$.slot").value("blue"))
				.andExpect(jsonPath("$.hostname").isNotEmpty())
				.andExpect(jsonPath("$.message").value("Auto Deployed via GitHub Actions + GHCR + Argo CD!"));
	}

	// 장애 시뮬레이션 속성(false) 설정 시 503 상태 및 DOWN 응답 반환 검증
	@Test
	void healthEndpointReturnsServiceUnavailableWhenUnhealthy() {
		// 장애 상태(false)로 HealthController 인스턴스 생성 및 응답 검증
		HealthController controller = new HealthController("v2-fail", "green", false);
		var response = controller.health();
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
		assertEquals("v2-fail", response.getHeaders().getFirst("X-App-Version"));
		assertEquals("green", response.getHeaders().getFirst("X-App-Slot"));
		assertNotNull(response.getBody());
		assertEquals("DOWN", response.getBody().get("status"));
		assertEquals("v2-fail", response.getBody().get("version"));
		assertEquals("green", response.getBody().get("slot"));
		assertFalse(response.getBody().get("hostname").isBlank());
	}

	// CI 파이프라인 검증용 설정 버전(v1-test) 응답 일치 테스트
	@Test
	void healthEndpointMatchesConfiguredVersionForCiCheck() throws Exception {
		mockMvc.perform(get("/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value("v1-test"));
	}
}
