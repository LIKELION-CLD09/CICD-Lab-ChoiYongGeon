/*
작성자: 최용건
작성일: 2026-12-07
설명: 공유 자원 권한, CRUD, 검색 및 소프트 삭제 검증
*/
package com.liontech.reservation;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;

import com.liontech.reservation.common.jwt.JwtProvider;
import com.liontech.reservation.domain.reservation.Reservation;
import com.liontech.reservation.domain.reservation.ReservationRepository;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import com.liontech.reservation.domain.resource.Resource;
import com.liontech.reservation.domain.resource.ResourceRepository;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;
import com.liontech.reservation.domain.user.Role;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import com.liontech.reservation.resource.dto.ResourceRequest;
import com.liontech.reservation.resource.exception.ResourceException;
import com.liontech.reservation.resource.service.ResourceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:resource_api_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
		"jwt.expiration-millis=3600000"
})
@AutoConfigureMockMvc
@Transactional
class ResourceApiTests {

	@Autowired private MockMvc mockMvc;
	@Autowired private UserRepository users;
	@Autowired private ResourceRepository resources;
	@Autowired private ReservationRepository reservations;
	@Autowired private PasswordEncoder passwordEncoder;
	@Autowired private JwtProvider jwtProvider;

	private User user;
	private String userToken;
	private String adminToken;

	// USER와 ADMIN 테스트 계정 및 인증 토큰 준비.
	@BeforeEach
	void setUp() {
		user = users.save(new User("resource-user@example.com", passwordEncoder.encode("password123"),
				"User", "Team", Role.USER));
		User admin = users.save(new User("resource-admin@example.com", passwordEncoder.encode("password123"),
				"Admin", "Team", Role.ADMIN));
		userToken = "Bearer " + jwtProvider.createToken(user.getEmail(), user.getRole());
		adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());
	}

	// 관리자 등록·수정 및 사용자 조회 권한 검증.
	@Test
	void adminCanCreateAndUpdateAndUsersCanOnlyRead() throws Exception {
		String room = """
				{"name":"Room A","type":"ROOM","location":"Floor 3","capacity":8,"amenities":"Screen"}
				""";
		mockMvc.perform(post("/api/admin/resources").contentType(MediaType.APPLICATION_JSON).content(room))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/admin/resources").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON).content(room))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/admin/resources").header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON).content(room))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.type").value("ROOM"))
				.andExpect(jsonPath("$.data.status").value("AVAILABLE"))
				.andExpect(jsonPath("$.data.capacity").value(8));

		Resource saved = resources.findAll().get(0);
		mockMvc.perform(put("/api/admin/resources/{id}", saved.getId()).header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Room B","location":"Floor 4","capacity":12,"amenities":"Whiteboard"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.name").value("Room B"))
				.andExpect(jsonPath("$.data.capacity").value(12));
		mockMvc.perform(get("/api/resources/{id}", saved.getId()).header("Authorization", userToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.amenities").value("Whiteboard"));
		mockMvc.perform(patch("/api/admin/resources/{id}/status", saved.getId()).header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"MAINTENANCE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.status").value("MAINTENANCE"));
	}

	// 자원 검색 조건 및 소프트 삭제 후 조회 제외 검증.
	@Test
	void searchFiltersAndSoftDeletePreserveTheEntity() throws Exception {
		Resource room = resources.save(Resource.builder().name("Meeting Room").type(ResourceType.ROOM)
				.status(ResourceStatus.AVAILABLE).location("Floor 2").capacity(12).build());
		resources.save(Resource.builder().name("Projector").type(ResourceType.EQUIPMENT)
				.status(ResourceStatus.UNAVAILABLE).location("Floor 2").modelName("Model A")
				.serialNumber("PROJECTOR-1").build());

		mockMvc.perform(get("/api/resources").header("Authorization", userToken)
						.param("type", "ROOM").param("status", "AVAILABLE").param("minCapacity", "10")
						.param("keyword", "meeting").param("page", "0").param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.totalElements").value(1))
				.andExpect(jsonPath("$.data.content[0].id").value(room.getId().intValue()));
		mockMvc.perform(get("/api/resources").header("Authorization", userToken).param("type", "EQUIPMENT"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.content[0].modelName").value("Model A"))
				.andExpect(jsonPath("$.data.content[0].serialNumber").value("PROJECTOR-1"));

		mockMvc.perform(delete("/api/admin/resources/{id}", room.getId()).header("Authorization", userToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/admin/resources/{id}", room.getId()).header("Authorization", adminToken))
				.andExpect(status().isNoContent());
		assertTrue(resources.findById(room.getId()).orElseThrow().isDeleted());
		assertNotNull(resources.findById(room.getId()).orElseThrow().getDeletedAt());
		mockMvc.perform(get("/api/resources/{id}", room.getId()).header("Authorization", userToken))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/resources").header("Authorization", userToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1));
		mockMvc.perform(put("/api/admin/resources/{id}", room.getId()).header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Room\",\"location\":\"Floor\"}"))
				.andExpect(status().isNotFound());
	}

	// 잘못된 입력 및 시리얼 번호 중복 차단 검증.
	@Test
	void rejectsInvalidInputAndDuplicateSerialNumbers() throws Exception {
		String equipment = """
				{"name":"Laptop","type":"EQUIPMENT","location":"Office",
				"category":"Computer","modelName":"Model X","serialNumber":"LAPTOP-1"}
				""";
		mockMvc.perform(post("/api/admin/resources").header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON).content(equipment))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.serialNumber").value("LAPTOP-1"));
		mockMvc.perform(post("/api/admin/resources").header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON).content(equipment))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("S002"));
		Resource room = resources.save(Resource.builder().name("Room").type(ResourceType.ROOM)
				.status(ResourceStatus.AVAILABLE).location("Floor").build());
		mockMvc.perform(put("/api/admin/resources/{id}", room.getId()).header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Room\",\"location\":\"Floor\",\"serialNumber\":\"LAPTOP-1\"}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("S002"));
		mockMvc.perform(post("/api/admin/resources").header("Authorization", adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\",\"type\":\"ROOM\",\"location\":\"Floor\",\"capacity\":-1}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
		mockMvc.perform(get("/api/resources").header("Authorization", userToken).param("size", "0"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/resources").header("Authorization", userToken).param("minCapacity", "-1"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/resources").header("Authorization", userToken).param("type", "INVALID"))
				.andExpect(status().isBadRequest());
	}

	// 유효 예약 존재 시 자원 상태 변경 차단 검증.
	@Test
	void activeReservationsPreventUnavailableStatus() throws Exception {
		Resource resource = resources.save(Resource.builder().name("Room").type(ResourceType.ROOM)
				.status(ResourceStatus.AVAILABLE).location("Floor").build());
		LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
		Reservation reservation = reservations.save(new Reservation(user, resource, now.minusMinutes(30),
				now.plusMinutes(30), "Meeting", ReservationStatus.APPROVED));
		mockMvc.perform(patch("/api/admin/resources/{id}/status", resource.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"UNAVAILABLE\"}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("S003"));
		reservations.delete(reservation);
		reservations.flush();
		reservations.save(new Reservation(user, resource, now.minusHours(2), now.minusHours(1),
				"Past meeting", ReservationStatus.APPROVED));
		mockMvc.perform(patch("/api/admin/resources/{id}/status", resource.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"UNAVAILABLE\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("UNAVAILABLE"));
	}

	// 데이터베이스 고유 제약 충돌의 오류 코드 변환 검증.
	@Test
	void duplicateSerialDatabaseViolationIsReportedAsConflict() {
		ResourceRepository repository = mock(ResourceRepository.class);
		when(repository.saveAndFlush(any(Resource.class))).thenThrow(new DataIntegrityViolationException(
				"duplicate", new SQLException("duplicate key", "23505")));
		ResourceService service = new ResourceService(repository, mock(ReservationRepository.class));
		var request = new ResourceRequest.Create("Laptop", ResourceType.EQUIPMENT, "Office",
				null, null, null, null, null, "SERIAL-1");

		ResourceException exception = assertThrows(ResourceException.class, () -> service.create(request));
		assertEquals("S002", exception.getCode());
	}

	// 자원 조회 및 관리 API의 Bearer 인증 명세 검증.
	@Test
	void openApiDocumentsResourceBearerAuthentication() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/resources'].get.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/admin/resources'].post.security[0].bearerAuth").isArray());
	}

	// Swagger의 자원 ID와 검색 조건 입력 항목 검증.
	@Test
	void openApiDocumentsResourceParameters() throws Exception {
		var result = mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/resources'].get.parameters[*].name",
						org.hamcrest.Matchers.containsInAnyOrder(
								"type", "status", "minCapacity", "keyword", "page", "size")));
		for (String operation : new String[] {
				"['/api/resources/{id}'].get",
				"['/api/admin/resources/{id}'].put",
				"['/api/admin/resources/{id}'].delete",
				"['/api/admin/resources/{id}/status'].patch"
		}) {
			String parameter = "$.paths" + operation + ".parameters[0]";
			result.andExpect(jsonPath(parameter + ".name").value("id"))
					.andExpect(jsonPath(parameter + ".in").value("path"))
					.andExpect(jsonPath(parameter + ".required").value(true))
					.andExpect(jsonPath(parameter + ".schema.type").value("integer"));
		}
	}
}
