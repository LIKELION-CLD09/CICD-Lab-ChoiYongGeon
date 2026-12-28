/*
작성자: 최용건
작성일: 2026-12-21
설명: S3 자격 증명 미설정 환경에서 애플리케이션 기동 및 /health 정상 응답 검증 테스트
*/
package com.liontech.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 빈 S3_ACCESS_KEY/S3_SECRET_KEY 환경에서의 Spring Boot 기동 검증 설정
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:s3_blank_creds_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"storage.s3.access-key=",
		"storage.s3.secret-key="
})
@AutoConfigureMockMvc
@Transactional
class S3BlankCredentialsStartupTests {

	@Autowired
	private MockMvc mockMvc;

	// S3 자격 증명 누락 시에도 /health 엔드포인트 정상 기동 및 UP 응답 검증
	@Test
	void applicationStartsAndServesHealthWithoutS3Credentials() throws Exception {
		mockMvc.perform(get("/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}
}
