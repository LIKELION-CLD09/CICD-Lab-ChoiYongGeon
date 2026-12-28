/*
작성자: 최용건
작성일: 2026-12-21
설명: /api/files 엔드포인트 인증 보호 및 업로드·조회·다운로드·Presigned URL·삭제 컨트롤러 테스트
*/
package com.liontech.reservation;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import com.liontech.reservation.storage.dto.FileItemResponse;
import com.liontech.reservation.storage.dto.FileUploadResponse;
import com.liontech.reservation.storage.dto.PresignedUrlResponse;
import com.liontech.reservation.storage.exception.StorageException;
import com.liontech.reservation.storage.service.S3StorageService;
import com.liontech.reservation.storage.service.S3StorageService.DownloadedFile;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 인메모리 H2 및 Mock S3StorageService 기반 파일 API 통합 테스트 설정
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:file_api_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class FileControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private S3StorageService s3StorageService;

	// 미인증 상태에서 /api/files 호출 시 401 반환 검증
	@Test
	void fileApiRejectsUnauthenticatedRequests() throws Exception {
		mockMvc.perform(get("/api/files"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("A001"));
	}

	// 인증 사용자 파일 업로드·목록·다운로드·Presigned URL·삭제 전체 흐름 검증
	@Test
	void authenticatedUserCanManageFiles() throws Exception {
		String token = signupAndLogin("s3user@example.com", "Pass1234!", "스토리지유저");
		String key = "uuid-sample.txt";
		byte[] bytes = "hello minio".getBytes(StandardCharsets.UTF_8);

		when(s3StorageService.upload(any()))
				.thenReturn(new FileUploadResponse("test-bucket", key, "text/plain", bytes.length));
		when(s3StorageService.list())
				.thenReturn(List.of(new FileItemResponse(key, bytes.length, Instant.parse("2026-12-21T00:00:00Z"))));
		when(s3StorageService.download(key))
				.thenReturn(new DownloadedFile(key, "text/plain", bytes));
		when(s3StorageService.createPresignedDownloadUrl(key, 120L))
				.thenReturn(new PresignedUrlResponse("test-bucket", key, "http://localhost:9000/test-bucket/" + key + "?sig=abc", 120L));
		doNothing().when(s3StorageService).delete(key);

		MockMultipartFile file = new MockMultipartFile("file", "sample.txt", "text/plain", bytes);
		mockMvc.perform(multipart("/api/files/upload")
						.file(file)
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bucket").value("test-bucket"))
				.andExpect(jsonPath("$.key").value(key))
				.andExpect(jsonPath("$.size").value(bytes.length));

		mockMvc.perform(get("/api/files")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].key").value(key));

		mockMvc.perform(get("/api/files/{key}", key)
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
				.andExpect(content().contentType(MediaType.TEXT_PLAIN))
				.andExpect(content().bytes(bytes));

		mockMvc.perform(get("/api/files/{key}/presigned-url", key)
						.param("expiresIn", "120")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.bucket").value("test-bucket"))
				.andExpect(jsonPath("$.expiresInSeconds").value(120))
				.andExpect(jsonPath("$.url").value(containsString("sig=abc")));

		mockMvc.perform(delete("/api/files/{key}", key)
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isNoContent());
	}

	// 존재하지 않는 파일 조회 시 404 및 S002 오류 코드 반환 검증
	@Test
	void missingFileReturnsNotFound() throws Exception {
		String token = signupAndLogin("s3missing@example.com", "Pass1234!", "미존재유저");
		when(s3StorageService.download("missing.txt"))
				.thenThrow(new StorageException(HttpStatus.NOT_FOUND, "S002", "요청한 파일을 찾을 수 없습니다."));

		mockMvc.perform(get("/api/files/{key}", "missing.txt")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("S002"));
	}

	// 테스트 계정 회원가입 및 로그인 JWT 토큰 발급 보조 메서드
	private String signupAndLogin(String email, String password, String name) throws Exception {
		String signupBody = """
				{"email":"%s","password":"%s","name":"%s","department":"인프라팀"}
				""".formatted(email, password, name);
		mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(signupBody))
				.andExpect(status().isCreated());

		String loginBody = """
				{"email":"%s","password":"%s"}
				""".formatted(email, password);
		String response = mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(loginBody))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		JsonNode node = objectMapper.readTree(response);
		return node.get("accessToken").asString();
	}
}
