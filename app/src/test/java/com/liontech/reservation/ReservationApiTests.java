/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 신청 API의 인증, 시간 및 자원 제약 검증
2026-12-08 수정: 초 및 마이크로초 단위 연속 예약과 입력 정밀도 검증 추가
2026-12-08 수정: 예약 소유권, 취소 및 관리자 상태 전이 검증 추가
2026-12-08 수정: 본인·관리자 예약 자원 검색 및 페이징 검증 추가
2026-12-08 수정: 예약 길이 제한 및 예약 가능 후보 조회 검증 추가
2026-12-09 수정: 노쇼 3회 누적 시 7일간 예약 제한 검증 추가
2026-12-09 수정: 사용 시작·완료, 자동 노쇼 및 정정 검증
2026-12-09 수정: 관리자 노쇼 필터와 정정 감사 정보 검증
*/
package com.liontech.reservation;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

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
import com.liontech.reservation.reservation.service.ReservationAutomation;
import com.liontech.reservation.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:reservation_api_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
		"jwt.expiration-millis=3600000"
})
@AutoConfigureMockMvc
@Transactional
class ReservationApiTests {

	private static final ZoneId KOREA_TIME_ZONE = ZoneId.of("Asia/Seoul");

	@Autowired private MockMvc mockMvc;
	@Autowired private UserRepository users;
	@Autowired private ResourceRepository resources;
	@Autowired private ReservationRepository reservations;
	@Autowired private PasswordEncoder passwordEncoder;
	@Autowired private JwtProvider jwtProvider;
	@Autowired private EntityManager entityManager;
	@Autowired private ReservationService reservationService;
	@Autowired private ReservationAutomation automation;

	private User user;
	private String userToken;

	// 인증된 사용자와 토큰 준비.
	@BeforeEach
	void setUp() {
		user = users.save(new User("reservation-user@example.com", passwordEncoder.encode("password123"),
				"User", "Team", Role.USER));
		userToken = "Bearer " + jwtProvider.createToken(user.getEmail(), user.getRole());
	}

	// 인증 사용자의 예약 신청은 PENDING 상태로 생성.
	@Test
	void createsPendingReservationForAuthenticatedUser() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), start, start.plusHours(1))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.resourceId").value(resource.getId().intValue()))
				.andExpect(jsonPath("$.data.status").value("PENDING"));
	}

	// 예약 신청 최소 30분 및 최대 8시간 경계 검증.
	@Test
	void enforcesReservationDurationLimits() throws Exception {
		LocalDateTime start = futureStart();
		assertBadTime(createResource(ResourceStatus.AVAILABLE), start, start.plusMinutes(29).plusSeconds(59));

		Resource minimum = createResource(ResourceStatus.AVAILABLE);
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(minimum.getId(), start, start.plusMinutes(30))))
				.andExpect(status().isCreated());

		Resource maximum = createResource(ResourceStatus.AVAILABLE);
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(maximum.getId(), start, start.plusHours(8))))
				.andExpect(status().isCreated());
		assertBadTime(createResource(ResourceStatus.AVAILABLE), start, start.plusHours(8).plusSeconds(1));
	}

	// 활성 예약과 겹치는 후보만 제외하고 취소 예약 및 맞닿는 경계 허용.
	@Test
	void returnsAvailableSlotsExcludingOnlyActiveOverlaps() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();
		reservations.save(new Reservation(user, resource, start.plusHours(1), start.plusHours(2),
				"Pending", ReservationStatus.PENDING));
		reservations.save(new Reservation(user, resource, start.plusHours(2), start.plusHours(3),
				"Canceled", ReservationStatus.CANCELED));
		reservations.save(new Reservation(user, resource, start.plusHours(3), start.plusHours(4),
				"Approved", ReservationStatus.APPROVED));

		mockMvc.perform(get("/api/resources/{id}/availability", resource.getId())
						.header("Authorization", userToken)
						.param("from", start.toString())
						.param("to", start.plusHours(4).toString())
						.param("durationMinutes", "60"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.resourceId").value(resource.getId().intValue()))
				.andExpect(jsonPath("$.data.durationMinutes").value(60))
				.andExpect(jsonPath("$.data.stepMinutes").value(30))
				.andExpect(jsonPath("$.data.slots.length()").value(2))
				.andExpect(jsonPath("$.data.slots[0]").value(start + ":00"))
				.andExpect(jsonPath("$.data.slots[1]").value(start.plusHours(2) + ":00"));
	}

	// 비예약 상태 자원은 빈 후보 목록, 비활성 자원은 404 반환.
	@Test
	void returnsNoSlotsForUnavailableResources() throws Exception {
		LocalDateTime start = futureStart();
		Resource unavailable = createResource(ResourceStatus.MAINTENANCE);
		mockMvc.perform(get("/api/resources/{id}/availability", unavailable.getId())
						.header("Authorization", userToken)
						.param("from", start.toString())
						.param("to", start.plusHours(2).toString())
						.param("durationMinutes", "60"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.slots.length()").value(0));

		Resource deactivated = createResource(ResourceStatus.AVAILABLE);
		deactivated.deactivate(LocalDateTime.now(KOREA_TIME_ZONE));
		mockMvc.perform(get("/api/resources/{id}/availability", deactivated.getId())
						.header("Authorization", userToken)
						.param("from", start.toString())
						.param("to", start.plusHours(2).toString())
						.param("durationMinutes", "60"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("S001"));
	}

	// 역전·초과 검색 기간, 예약 길이 및 간격 오류를 400으로 거부.
	@Test
	void rejectsInvalidAvailabilityParameters() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();

		mockMvc.perform(get("/api/resources/{id}/availability", resource.getId())
						.header("Authorization", userToken)
						.param("from", start.toString())
						.param("to", start.plusDays(7).toString())
						.param("durationMinutes", "480")
						.param("stepMinutes", "480"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.slots.length()").value(21));

		assertAvailabilityBadRequest(resource, start.plusHours(1), start, "60", "30");
		assertAvailabilityBadRequest(resource, start, start.plusDays(7).plusSeconds(1), "60", "30");
		assertAvailabilityBadRequest(resource, start, start.plusHours(2), "29", "30");
		assertAvailabilityBadRequest(resource, start, start.plusHours(2), "481", "30");
		assertAvailabilityBadRequest(resource, start, start.plusHours(2), "60", "0");
	}

	// 과거 시각, 시작과 종료가 같거나 역전된 신청을 400으로 거부.
	@Test
	void rejectsPastAndNonPositiveReservationIntervals() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime future = futureStart();

		assertBadTime(resource, future.minusDays(3), future);
		assertBadTime(resource, future, future);
		assertBadTime(resource, future.plusHours(1), future);
	}

	// 점검·사용 불가 상태 및 비활성화 자원의 신청 거부.
	@Test
	void rejectsUnavailableAndDeactivatedResources() throws Exception {
		LocalDateTime start = futureStart();
		for (ResourceStatus resourceStatus : List.of(ResourceStatus.MAINTENANCE, ResourceStatus.UNAVAILABLE)) {
			Resource resource = createResource(resourceStatus);
			mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
							.contentType(MediaType.APPLICATION_JSON)
							.content(request(resource.getId(), start, start.plusHours(1))))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("R003"));
		}

		Resource deactivated = createResource(ResourceStatus.AVAILABLE);
		deactivated.deactivate(LocalDateTime.now(KOREA_TIME_ZONE));
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(deactivated.getId(), start, start.plusHours(1))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("R001"));
	}

	// 부분 겹침, 포함 및 완전 일치 예약을 모두 409로 거부.
	@Test
	void rejectsEveryOverlappingIntervalShape() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();
		LocalDateTime end = start.plusHours(2);
		reservations.save(new Reservation(user, resource, start, end, "Existing", ReservationStatus.PENDING));

		for (LocalDateTime[] interval : new LocalDateTime[][] {
				{start.minusHours(1), start.plusHours(1)},
				{start.plusHours(1), end.plusHours(1)},
				{start.plusMinutes(30), end.minusMinutes(30)},
				{start.minusHours(1), end.plusHours(1)},
				{start, end}
		}) {
			mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
							.contentType(MediaType.APPLICATION_JSON)
							.content(request(resource.getId(), interval[0], interval[1])))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("R004"));
		}
	}

	// 기존 예약 시작·종료와 맞닿는 연속 이용은 허용.
	@Test
	void allowsAdjacentReservations() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();
		LocalDateTime end = start.plusHours(1);
		reservations.save(new Reservation(user, resource, start, end, "Existing", ReservationStatus.APPROVED));

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), start.minusHours(1), start)))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), end, end.plusHours(1))))
				.andExpect(status().isCreated());
	}

	// 첫 신청을 저장하고 다시 읽은 뒤 정확히 맞닿는 두 번째 신청을 허용.
	@Test
	void allowsConsecutiveApiRequestsAtSecondPrecision() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = LocalDateTime.now(KOREA_TIME_ZONE).plusDays(2)
				.withHour(5).withMinute(31).withSecond(11).withNano(0);
		LocalDateTime boundary = start.plusHours(1);

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), start, boundary)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.endTime").value(boundary.toString()));
		entityManager.flush();
		entityManager.clear();

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), boundary.minusSeconds(1), boundary.plusHours(1))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("R004"));
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), boundary, boundary.plusHours(1))))
				.andExpect(status().isCreated());
	}

	// 밀리초 입력을 저장·재조회한 뒤 맞닿는 예약과 실제 마이크로초 겹침 검증.
	@Test
	void preservesFractionalSecondsForAdjacentReservations() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = LocalDateTime.now(KOREA_TIME_ZONE).plusDays(2)
				.withHour(5).withMinute(31).withSecond(10).withNano(711_000_000);
		LocalDateTime boundary = start.plusHours(1);
		String first = """
				{"resourceId":%d,"startTime":"%sZ","endTime":"%sZ","purpose":"Meeting"}
				""".formatted(resource.getId(), start, boundary);
		String second = """
				{"resourceId":%d,"startTime":"%sZ","endTime":"%sZ","purpose":"Meeting"}
				""".formatted(resource.getId(), boundary, boundary.plusHours(1));

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON).content(first))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.endTime").value(boundary.toString()));
		entityManager.flush();
		entityManager.clear();
		assertEquals(boundary, reservations.findAll().get(0).getEndTime());

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), boundary.minusNanos(1000), boundary.plusHours(1))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("R004"));
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON).content(second))
				.andExpect(status().isCreated());
	}

	// 데이터베이스가 보존할 수 없는 나노초 정밀도 입력은 거부.
	@Test
	void rejectsTimesMorePreciseThanMicroseconds() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart().withNano(711_000_001);

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), start, start.plusHours(1))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("R002"));
	}

	// 취소된 예약은 겹침 검사 대상에서 제외.
	@Test
	void ignoresCanceledReservationsWhenCheckingOverlap() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();
		reservations.save(new Reservation(user, resource, start, start.plusHours(1),
				"Canceled", ReservationStatus.CANCELED));

		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), start, start.plusHours(1))))
				.andExpect(status().isCreated());
	}

	// 인증과 예약 API의 OpenAPI 계약 검증.
	@Test
	void requiresAuthenticationAndDocumentsReservationResponses() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();
		mockMvc.perform(post("/api/reservations").contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), start, start.plusHours(1))))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/reservations'].post.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/reservations'].post.responses['201']").exists())
				.andExpect(jsonPath("$.paths['/api/reservations'].post.responses['400']").exists())
				.andExpect(jsonPath("$.paths['/api/reservations'].post.responses['404']").exists())
				.andExpect(jsonPath("$.paths['/api/reservations'].post.responses['409'].description")
						.value("자원 이용 불가, 예약 시간 중복 또는 노쇼 패널티로 예약 제한"))
				.andExpect(jsonPath("$.paths['/api/admin/reservations/{id}/no-show'].patch.description")
						.value("APPROVED 예약을 NO_SHOW로 전환합니다. 사용자 누적 노쇼 횟수가 3의 배수에 도달하면 7일간 신규 예약을 제한합니다."));
	}

	// 예약 목록은 본인 데이터만 반환하며 상태·시작일·페이징 조건 적용.
	@Test
	void listsOnlyOwnReservationsAndFiltersByStatusAndStartDate() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		User other = users.save(new User("other@example.com", "password", "Other", "Team", Role.USER));
		LocalDateTime start = futureStart();
		Reservation mine = reservations.save(new Reservation(user, resource, start, start.plusHours(1),
				"Mine", ReservationStatus.PENDING));
		reservations.save(new Reservation(user, resource, start.plusDays(1), start.plusDays(1).plusHours(1),
				"Approved", ReservationStatus.APPROVED));
		reservations.save(new Reservation(other, resource, start, start.plusHours(1),
				"Other", ReservationStatus.PENDING));

		mockMvc.perform(get("/api/reservations/me").header("Authorization", userToken)
						.param("status", "PENDING").param("fromDate", start.toLocalDate().toString())
						.param("toDate", start.toLocalDate().toString()).param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.totalElements").value(1))
				.andExpect(jsonPath("$.data.content[0].id").value(mine.getId().intValue()));
		mockMvc.perform(get("/api/reservations/me").header("Authorization", userToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2));
		mockMvc.perform(get("/api/reservations/me").header("Authorization", userToken)
						.param("fromDate", "2026-12-10").param("toDate", "2026-12-09"))
				.andExpect(status().isBadRequest());
	}

	// 자원 ID 검색은 본인 예약 범위 안에서만 적용.
	@Test
	void filtersMyReservationsByResourceWithoutExposingOtherUsers() throws Exception {
		Resource first = createResource(ResourceStatus.AVAILABLE);
		Resource second = createResource(ResourceStatus.AVAILABLE);
		User other = users.save(new User("other-search@example.com", "password", "Other", "Team", Role.USER));
		LocalDateTime start = futureStart();
		Reservation mine = reservations.save(new Reservation(user, first, start, start.plusHours(1),
				"Mine", ReservationStatus.PENDING));
		reservations.save(new Reservation(other, first, start, start.plusHours(1),
				"Other", ReservationStatus.PENDING));
		reservations.save(new Reservation(user, second, start, start.plusHours(1),
				"Other resource", ReservationStatus.PENDING));

		mockMvc.perform(get("/api/reservations/me").header("Authorization", userToken)
						.param("resourceId", first.getId().toString()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
				.andExpect(jsonPath("$.data.content[0].id").value(mine.getId().intValue()));
		mockMvc.perform(get("/api/reservations/me").header("Authorization", userToken).param("resourceId", "0"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
	}

	// 관리자 전체 검색은 여러 사용자를 포함하며 상태·자원·기간·페이징 조건을 함께 적용.
	@Test
	void adminSearchFiltersAllReservationsAndPaginates() throws Exception {
		User admin = users.save(new User("admin-search@example.com", "password", "Admin", "Team", Role.ADMIN));
		User other = users.save(new User("other-search@example.com", "password", "Other", "Team", Role.USER));
		String adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());
		Resource first = createResource(ResourceStatus.AVAILABLE);
		Resource second = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart().toLocalDate().atStartOfDay();
		Reservation firstMatch = reservations.save(new Reservation(user, first, start, start.plusHours(1),
				"First", ReservationStatus.PENDING));
		Reservation secondMatch = reservations.save(new Reservation(other, first, start.plusHours(23),
				start.plusDays(1), "Second", ReservationStatus.PENDING));
		reservations.save(new Reservation(other, first, start.plusDays(1), start.plusDays(1).plusHours(1),
				"Different date", ReservationStatus.PENDING));
		reservations.save(new Reservation(other, first, start.minusNanos(1000), start.plusHours(1),
				"Before date", ReservationStatus.PENDING));
		reservations.save(new Reservation(user, first, start, start.plusHours(1),
				"Different status", ReservationStatus.APPROVED));
		reservations.save(new Reservation(user, second, start, start.plusHours(1),
				"Different resource", ReservationStatus.PENDING));

		for (int page = 0; page < 2; page++) {
			Reservation expected = page == 0 ? firstMatch : secondMatch;
			mockMvc.perform(get("/api/admin/reservations").header("Authorization", adminToken)
							.param("resourceId", first.getId().toString()).param("status", "PENDING")
							.param("fromDate", start.toLocalDate().toString())
							.param("toDate", start.toLocalDate().toString())
							.param("page", Integer.toString(page)).param("size", "1"))
					.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
					.andExpect(jsonPath("$.data.totalPages").value(2))
					.andExpect(jsonPath("$.data.number").value(page))
					.andExpect(jsonPath("$.data.content[0].id").value(expected.getId().intValue()));
		}
		mockMvc.perform(get("/api/admin/reservations").header("Authorization", adminToken)
						.param("resourceId", "999999"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
		mockMvc.perform(get("/api/admin/reservations").header("Authorization", userToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/reservations")).andExpect(status().isUnauthorized());
		for (String[] invalid : new String[][] {
				{"resourceId", "-1"}, {"page", "-1"}, {"size", "0"}, {"status", "INVALID"}, {"fromDate", "invalid"}
		}) {
			mockMvc.perform(get("/api/admin/reservations").header("Authorization", adminToken)
							.param(invalid[0], invalid[1]))
					.andExpect(status().isBadRequest());
		}
		mockMvc.perform(get("/api/admin/reservations").header("Authorization", adminToken)
						.param("fromDate", "2026-12-10").param("toDate", "2026-12-09"))
				.andExpect(status().isBadRequest());
	}

	// Swagger 문서에서 두 예약 목록의 조건 및 Bearer 인증 확인.
	@Test
	void openApiDocumentsReservationSearchParameters() throws Exception {
		var result = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
		for (String path : new String[] {"['/api/reservations/me']", "['/api/admin/reservations']"}) {
			result.andExpect(jsonPath("$.paths" + path + ".get.security[0].bearerAuth").isArray())
					.andExpect(jsonPath("$.paths" + path + ".get.parameters[*].name",
							org.hamcrest.Matchers.containsInAnyOrder(
									"status", "resourceId", "fromDate", "toDate", "page", "size")));
		}
		mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
	}

	// 타인의 예약 상세 및 취소 접근은 상태나 시각과 무관하게 거부.
	@Test
	void enforcesOwnershipForDetailAndCancellation() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		User other = users.save(new User("other@example.com", "password", "Other", "Team", Role.USER));
		LocalDateTime start = futureStart();
		Reservation mine = reservations.save(new Reservation(user, resource, start, start.plusHours(1),
				"Mine", ReservationStatus.PENDING));
		Reservation theirs = reservations.save(new Reservation(other, resource, start, start.plusHours(1),
				"Other", ReservationStatus.PENDING));

		mockMvc.perform(get("/api/reservations/{id}", mine.getId()).header("Authorization", userToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(user.getId().intValue()));
		mockMvc.perform(get("/api/reservations/{id}", theirs.getId()).header("Authorization", userToken))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("A004"));
		mockMvc.perform(patch("/api/reservations/{id}/cancel", theirs.getId()).header("Authorization", userToken))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("A004"));
		mockMvc.perform(get("/api/reservations/{id}", 999999).header("Authorization", userToken))
				.andExpect(status().isNotFound());
	}

	// PENDING 및 APPROVED 상태에 한해 시작 10분 전까지 취소 가능.
	@Test
	void cancelsOwnActiveReservationsBeforeDeadlineOnly() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE);
		for (ReservationStatus active : List.of(ReservationStatus.PENDING, ReservationStatus.APPROVED)) {
			Reservation reservation = reservations.save(new Reservation(user, resource, now.plusMinutes(11),
					now.plusHours(1), "Meeting", active));
			mockMvc.perform(patch("/api/reservations/{id}/cancel", reservation.getId())
							.header("Authorization", userToken))
					.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELED"));
			entityManager.flush();
			entityManager.clear();
			assertEquals(ReservationStatus.CANCELED, reservations.findById(reservation.getId()).orElseThrow().getStatus());
			mockMvc.perform(patch("/api/reservations/{id}/cancel", reservation.getId())
							.header("Authorization", userToken))
					.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("R006"));
		}
		Reservation late = reservations.save(new Reservation(user, resource, now.plusMinutes(9),
				now.plusHours(1), "Late", ReservationStatus.PENDING));
		mockMvc.perform(patch("/api/reservations/{id}/cancel", late.getId()).header("Authorization", userToken))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("R007"));
	}

	// 시작 10분 전 정각은 허용하고 그 다음 순간은 거부.
	@Test
	void cancellationDeadlineIncludesExactBoundary() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 10, 10, 0);
		Reservation reservation = new Reservation(user, createResource(ResourceStatus.AVAILABLE), start,
				start.plusHours(1), "Meeting", ReservationStatus.PENDING);
		assertTrue(reservation.isBeforeCancellationDeadline(start.minusMinutes(10)));
		assertFalse(reservation.isBeforeCancellationDeadline(start.minusMinutes(10).plusNanos(1000)));
	}

	// 승인·반려·반납·노쇼 전이와 반려 사유 및 관리자 권한 검증.
	@Test
	void adminTransitionsAndRejectReasonAreEnforced() throws Exception {
		User admin = users.save(new User("admin-reservation@example.com", "password", "Admin", "Team", Role.ADMIN));
		String adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();
		Reservation pending = reservations.save(new Reservation(user, resource, start, start.plusHours(1),
				"Pending", ReservationStatus.PENDING));
		Reservation rejected = reservations.save(new Reservation(user, resource, start, start.plusHours(1),
				"Reject", ReservationStatus.PENDING));
		Reservation noShow = reservations.save(new Reservation(user, resource, start, start.plusHours(1),
				"No show", ReservationStatus.APPROVED));

		mockMvc.perform(patch("/api/admin/reservations/{id}/approve", pending.getId())
						.header("Authorization", userToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/reservations/{id}/approve", pending.getId()))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(patch("/api/admin/reservations/{id}/approve", pending.getId())
						.header("Authorization", adminToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("APPROVED"));
		mockMvc.perform(patch("/api/admin/reservations/{id}/approve", pending.getId())
						.header("Authorization", adminToken))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("R006"));
		mockMvc.perform(patch("/api/admin/reservations/{id}/return", pending.getId())
						.header("Authorization", adminToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("RETURNED"));
		mockMvc.perform(patch("/api/admin/reservations/{id}/no-show", pending.getId())
						.header("Authorization", adminToken))
				.andExpect(status().isConflict());
		mockMvc.perform(patch("/api/admin/reservations/{id}/reject", rejected.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"rejectReason\":\"  \"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(patch("/api/admin/reservations/{id}/reject", rejected.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(patch("/api/admin/reservations/{id}/reject", rejected.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"rejectReason\":\"Maintenance\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REJECTED"))
				.andExpect(jsonPath("$.data.rejectReason").value("Maintenance"));
		entityManager.flush();
		entityManager.clear();
		assertEquals("Maintenance", reservations.findById(rejected.getId()).orElseThrow().getRejectReason());
		mockMvc.perform(patch("/api/admin/reservations/{id}/approve", rejected.getId())
						.header("Authorization", adminToken))
				.andExpect(status().isConflict());
		mockMvc.perform(patch("/api/admin/reservations/{id}/no-show", noShow.getId())
						.header("Authorization", adminToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("NO_SHOW"));
	}

	@Test
	void blocksNewReservationsForSevenDaysAfterEveryThirdNoShow() throws Exception {
		User admin = users.save(new User("admin-no-show@example.com", "password", "Admin", "Team", Role.ADMIN));
		String adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime start = futureStart();

		for (int index = 0; index < 3; index++) {
			Reservation noShow = reservations.save(new Reservation(user, resource, start.plusHours(index * 2),
					start.plusHours(index * 2 + 1), "No show", ReservationStatus.APPROVED));
			mockMvc.perform(patch("/api/admin/reservations/{id}/no-show", noShow.getId())
							.header("Authorization", adminToken))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.data.status").value("NO_SHOW"));
			if (index == 1) {
				Resource prePenaltyResource = createResource(ResourceStatus.AVAILABLE);
				mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(request(prePenaltyResource.getId(), start, start.plusHours(1))))
						.andExpect(status().isCreated());
			}
		}

		entityManager.flush();
		entityManager.clear();
		User penalizedUser = users.findById(user.getId()).orElseThrow();
		LocalDateTime blockedUntil = penalizedUser.getReservationBlockedUntil();
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE);
		assertTrue(penalizedUser.isReservationBlocked(now));
		assertTrue(penalizedUser.isReservationBlocked(blockedUntil.minusNanos(1)));
		assertFalse(penalizedUser.isReservationBlocked(blockedUntil));
		assertTrue(blockedUntil.isAfter(now.plusDays(6)));
		assertTrue(blockedUntil.isBefore(now.plusDays(7).plusMinutes(1)));

		Resource bookingResource = createResource(ResourceStatus.AVAILABLE);
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(bookingResource.getId(), start, start.plusHours(1))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("R008"));
	}

	@Test
	void checkInAndNoShowHaveExclusiveTimeBoundaries() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 10, 10, 0);
		Reservation reservation = new Reservation(user, createResource(ResourceStatus.AVAILABLE), start,
				start.plusHours(1), "Meeting", ReservationStatus.APPROVED);
		assertFalse(reservation.canStartUse(start.minusNanos(1000)));
		assertTrue(reservation.canStartUse(start));
		assertTrue(reservation.canStartUse(start.plusMinutes(30).minusNanos(1000)));
		assertFalse(reservation.isDueForNoShow(start.plusMinutes(30).minusNanos(1000)));
		assertFalse(reservation.canStartUse(start.plusMinutes(30)));
		assertTrue(reservation.isDueForNoShow(start.plusMinutes(30)));
		reservation.changeStatus(ReservationStatus.IN_USE, null);
		assertFalse(reservation.isDueForNoShow(start.plusHours(1)));
	}

	@Test
	void ownerStartsAndCompletesWhileActiveUseStillBlocksOverlaps() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE).withNano(0);
		Reservation reservation = reservations.save(new Reservation(user, resource, now.minusMinutes(1),
				now.plusHours(2), "Meeting", ReservationStatus.APPROVED));
		User other = users.save(new User("check-in-other@example.com", "password", "Other", "Team", Role.USER));
		String otherToken = "Bearer " + jwtProvider.createToken(other.getEmail(), other.getRole());

		mockMvc.perform(patch("/api/reservations/{id}/start", reservation.getId()).header("Authorization", otherToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/reservations/{id}/complete", reservation.getId()).header("Authorization", userToken))
				.andExpect(status().isConflict());
		mockMvc.perform(patch("/api/reservations/{id}/start", reservation.getId()).header("Authorization", userToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("IN_USE"));
		LocalDateTime overlapStart = now.plusMinutes(5);
		mockMvc.perform(post("/api/reservations").header("Authorization", otherToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request(resource.getId(), overlapStart, overlapStart.plusMinutes(30))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("R004"));
		reservationService.markNoShowIfDue(reservation.getId(), now.plusHours(1));
		mockMvc.perform(patch("/api/reservations/{id}/complete", reservation.getId()).header("Authorization", userToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("RETURNED"));
	}

	@Test
	void startUseRejectsBeforeStartAndAfterGracePeriod() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE).withNano(0);
		Reservation early = reservations.save(new Reservation(user, resource, now.plusMinutes(1),
				now.plusHours(1), "Early", ReservationStatus.APPROVED));
		Reservation late = reservations.save(new Reservation(user, resource, now.minusMinutes(31),
				now.plusMinutes(29), "Late", ReservationStatus.APPROVED));
		for (Reservation reservation : List.of(early, late)) {
			mockMvc.perform(patch("/api/reservations/{id}/start", reservation.getId())
							.header("Authorization", userToken))
					.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("R010"));
		}
	}

	@Test
	void automationMarksDueNoShowsAndAdminCorrectionRecalculatesPenalty() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE).withNano(0);
		for (int index = 0; index < 3; index++) {
			Reservation reservation = reservations.save(new Reservation(user, resource, now.minusHours(2 + index),
					now.minusHours(1 + index), "Missed", ReservationStatus.APPROVED));
			reservationService.markNoShowIfDue(reservation.getId(), now.minusMinutes(3 - index));
		}
		entityManager.flush();
		entityManager.clear();
		assertTrue(users.findById(user.getId()).orElseThrow().isReservationBlocked(now));
		Reservation corrected = reservations.findAll().stream()
				.filter(item -> item.getStatus() == ReservationStatus.NO_SHOW).findFirst().orElseThrow();
		User admin = users.save(new User("correction-admin@example.com", "password", "Admin", "Team", Role.ADMIN));
		String adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());
		mockMvc.perform(get("/api/admin/reservations").param("status", "NO_SHOW")
						.header("Authorization", adminToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(3));
		mockMvc.perform(patch("/api/admin/reservations/{id}/correct-no-show", corrected.getId())
						.header("Authorization", userToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/reservations/{id}/correct-no-show", corrected.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"correctionReason\":\"관리자 확인 결과 실제 사용함\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.status").value("RETURNED"))
				.andExpect(jsonPath("$.data.noShowCorrectionReason").value("관리자 확인 결과 실제 사용함"))
				.andExpect(jsonPath("$.data.noShowCorrectedAt").isNotEmpty())
				.andExpect(jsonPath("$.data.noShowCorrectedByName").value("Admin"));
		entityManager.flush();
		entityManager.clear();
		assertFalse(users.findById(user.getId()).orElseThrow().isReservationBlocked(now));
		assertEquals(2, reservations.countByUser_IdAndStatus(user.getId(), ReservationStatus.NO_SHOW));
		Reservation savedCorrection = reservations.findById(corrected.getId()).orElseThrow();
		assertEquals("관리자 확인 결과 실제 사용함", savedCorrection.getNoShowCorrectionReason());
		assertEquals(admin.getId(), savedCorrection.getNoShowCorrectedBy().getId());
		mockMvc.perform(get("/api/admin/reservations").param("status", "NO_SHOW")
						.header("Authorization", adminToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2));
	}

	@Test
	void requiresNonBlankCorrectionReasonOfAtMost255Characters() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE).withNano(0);
		Reservation reservation = reservations.save(new Reservation(user, resource, now.minusHours(2),
				now.minusHours(1), "Missed", ReservationStatus.APPROVED));
		reservationService.markNoShowIfDue(reservation.getId(), now);
		User admin = users.save(new User("reason-admin@example.com", "password", "Admin", "Team", Role.ADMIN));
		String adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());

		mockMvc.perform(patch("/api/admin/reservations/{id}/correct-no-show", reservation.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"correctionReason\":\"  \"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(patch("/api/admin/reservations/{id}/correct-no-show", reservation.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"correctionReason\":\"" + "x".repeat(256) + "\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void schedulerMarksOnlyOverdueApprovedReservations() {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE).withNano(0);
		Reservation overdue = reservations.save(new Reservation(user, resource, now.minusMinutes(31),
				now.plusMinutes(29), "Overdue", ReservationStatus.APPROVED));
		Reservation active = reservations.save(new Reservation(user, resource, now.minusMinutes(31),
				now.plusMinutes(29), "Active", ReservationStatus.IN_USE));
		Reservation notYetDue = reservations.save(new Reservation(user, resource, now.minusMinutes(29),
				now.plusMinutes(31), "Not due", ReservationStatus.APPROVED));

		automation.processNoShows();
		automation.processNoShows();
		entityManager.flush();
		entityManager.clear();
		assertEquals(ReservationStatus.NO_SHOW, reservations.findById(overdue.getId()).orElseThrow().getStatus());
		assertEquals(ReservationStatus.IN_USE, reservations.findById(active.getId()).orElseThrow().getStatus());
		assertEquals(ReservationStatus.APPROVED, reservations.findById(notYetDue.getId()).orElseThrow().getStatus());
		assertEquals(1, reservations.countByUser_IdAndStatus(user.getId(), ReservationStatus.NO_SHOW));
	}

	@Test
	void automaticNoShowSelectionExcludesReservationsBeforeActivation() {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime cutoff = LocalDateTime.now(KOREA_TIME_ZONE).minusHours(2).withNano(0);
		Reservation old = reservations.save(new Reservation(user, resource, cutoff.minusMinutes(1),
				cutoff.plusMinutes(59), "Before deployment", ReservationStatus.APPROVED));
		Reservation eligible = reservations.save(new Reservation(user, resource, cutoff,
				cutoff.plusHours(1), "At deployment", ReservationStatus.APPROVED));
		ReservationAutomation afterDeployment =
				new ReservationAutomation(reservations, reservationService, cutoff);
		afterDeployment.processNoShows();
		entityManager.flush();
		entityManager.clear();
		assertEquals(ReservationStatus.APPROVED, reservations.findById(old.getId()).orElseThrow().getStatus());
		assertEquals(ReservationStatus.NO_SHOW, reservations.findById(eligible.getId()).orElseThrow().getStatus());
	}

	@Test
	void correctingAnEarlierNoShowRecalculatesTheRemainingThirdNoShow() throws Exception {
		Resource resource = createResource(ResourceStatus.AVAILABLE);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE).withNano(0);
		Reservation first = null;
		for (int index = 0; index < 4; index++) {
			Reservation reservation = reservations.save(new Reservation(user, resource, now.minusDays(8),
					now.minusDays(8).plusHours(1), "Missed", ReservationStatus.APPROVED));
			if (index == 0) first = reservation;
			reservationService.markNoShowIfDue(reservation.getId(), now.minusDays(4 - index));
		}
		User admin = users.save(new User("recalculate-admin@example.com", "password", "Admin", "Team", Role.ADMIN));
		String adminToken = "Bearer " + jwtProvider.createToken(admin.getEmail(), admin.getRole());
		mockMvc.perform(patch("/api/admin/reservations/{id}/correct-no-show", first.getId())
						.header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
						.content("{\"correctionReason\":\"중복 노쇼 처리 확인\"}"))
				.andExpect(status().isOk());
		entityManager.flush();
		entityManager.clear();
		assertEquals(now.plusDays(6), users.findById(user.getId()).orElseThrow().getReservationBlockedUntil());
	}

	@Test
	void documentsLifecycleAuthorizationAndErrors() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/reservations/{id}/start'].patch.responses['409']").exists())
				.andExpect(jsonPath("$.paths['/api/reservations/{id}/complete'].patch.responses['403']").exists())
				.andExpect(jsonPath("$.paths['/api/admin/reservations/{id}/correct-no-show'].patch.responses['403']").exists())
				.andExpect(jsonPath("$.paths['/api/admin/reservations/{id}/correct-no-show'].patch.requestBody").exists())
				.andExpect(jsonPath("$.paths['/api/reservations/{id}/cancel'].patch.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/reservations/{id}/cancel'].patch.responses['403']").exists())
				.andExpect(jsonPath("$.paths['/api/reservations/{id}/cancel'].patch.responses['409']").exists())
				.andExpect(jsonPath("$.paths['/api/admin/reservations/{id}/reject'].patch.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/admin/reservations/{id}/reject'].patch.responses['400']").exists())
				.andExpect(jsonPath("$.paths['/api/admin/reservations/{id}/reject'].patch.responses['409']").exists())
				.andExpect(jsonPath("$.paths['/api/resources/{id}/availability'].get.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/resources/{id}/availability'].get.responses['400']").exists())
				.andExpect(jsonPath("$.paths['/api/resources/{id}/availability'].get.responses['404']").exists());
	}

	private void assertBadTime(Resource resource, LocalDateTime start, LocalDateTime end) throws Exception {
		mockMvc.perform(post("/api/reservations").header("Authorization", userToken)
						.contentType(MediaType.APPLICATION_JSON).content(request(resource.getId(), start, end)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("R002"));
	}

	private void assertAvailabilityBadRequest(Resource resource, LocalDateTime from, LocalDateTime to,
			String durationMinutes, String stepMinutes) throws Exception {
		mockMvc.perform(get("/api/resources/{id}/availability", resource.getId())
						.header("Authorization", userToken)
						.param("from", from.toString())
						.param("to", to.toString())
						.param("durationMinutes", durationMinutes)
						.param("stepMinutes", stepMinutes))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("C001"));
	}

	private Resource createResource(ResourceStatus status) {
		return resources.save(Resource.builder().name("Room").type(ResourceType.ROOM)
				.status(status).location("Floor").build());
	}

	private LocalDateTime futureStart() {
		return LocalDateTime.now(KOREA_TIME_ZONE).plusDays(2).withSecond(0).withNano(0);
	}

	private String request(Long resourceId, LocalDateTime start, LocalDateTime end) {
		return """
				{"resourceId":%d,"startTime":"%s","endTime":"%s","purpose":"Meeting"}
				""".formatted(resourceId, start, end);
	}
}
