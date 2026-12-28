/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 관리 애플리케이션 통합 테스트
2026-12-07 수정: 엔티티 및 데이터베이스 검증 설명 정리
2026-12-09 수정: 노쇼 예약 제한 컬럼의 ERD 검증 반영
2026-12-09 수정: 노쇼 및 사용 시작 시각 컬럼 검증 반영
2026-12-09 수정: 노쇼 정정 감사 컬럼 ERD 검증 반영
*/
package com.liontech.reservation;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;

import javax.sql.DataSource;

import com.liontech.reservation.domain.reservation.Reservation;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import com.liontech.reservation.domain.resource.Resource;
import com.liontech.reservation.domain.resource.ResourceRepository;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;
import com.liontech.reservation.domain.user.Role;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:reservation_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false"
})
@Transactional
class ReservationApplicationTests {

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private ResourceRepository resourceRepository;

	// 시드 비활성화 시 초기 데이터 미생성 검증.
	@Test
	void doesNotSeedDataWhenDisabled() {
		assertFalse(userRepository.existsByEmail("admin@liontech.co.kr"));
		assertFalse(userRepository.existsByEmail("user1@liontech.co.kr"));
		assertFalse(userRepository.existsByEmail("user2@liontech.co.kr"));
		assertFalse(resourceRepository.existsByNameAndType("회의실 A", ResourceType.ROOM));
		assertFalse(resourceRepository.existsBySerialNumber("SEED-LAPTOP-01"));
	}

	// ERD 테이블, 컬럼 및 외래 키 구성 검증.
	@Test
	void createsErdTablesAndColumns() throws SQLException {
		try (var connection = dataSource.getConnection()) {
			DatabaseMetaData metadata = connection.getMetaData();
			assertEquals(Set.of("ID", "EMAIL", "PASSWORD", "NAME", "DEPARTMENT", "ROLE", "RESERVATION_BLOCKED_UNTIL",
					"CREATED_AT", "UPDATED_AT"),
					columns(metadata, "USERS"));
			assertEquals(Set.of("ID", "NAME", "TYPE", "STATUS", "LOCATION", "DESCRIPTION", "CAPACITY", "AMENITIES",
					"CATEGORY", "MODEL_NAME", "SERIAL_NUMBER", "IS_DELETED", "DELETED_AT", "CREATED_AT", "UPDATED_AT"),
					columns(metadata, "RESOURCES"));
			assertEquals(Set.of("ID", "USER_ID", "RESOURCE_ID", "START_TIME", "END_TIME", "PURPOSE", "STATUS",
					"REJECT_REASON", "NO_SHOW_AT", "USE_STARTED_AT", "NO_SHOW_CORRECTION_REASON",
					"NO_SHOW_CORRECTED_AT", "NO_SHOW_CORRECTED_BY_ID", "CREATED_AT", "UPDATED_AT"),
					columns(metadata, "RESERVATIONS"));
			try (ResultSet role = metadata.getColumns(null, "PUBLIC", "USERS", "ROLE")) {
				assertTrue(role.next());
				assertEquals(Types.VARCHAR, role.getInt("DATA_TYPE"));
				assertEquals(20, role.getInt("COLUMN_SIZE"));
			}
			try (ResultSet serial = metadata.getColumns(null, "PUBLIC", "RESOURCES", "SERIAL_NUMBER")) {
				assertTrue(serial.next());
				assertEquals(100, serial.getInt("COLUMN_SIZE"));
				assertEquals(DatabaseMetaData.columnNullable, serial.getInt("NULLABLE"));
			}
			// 예약의 사용자 및 자원 외래 키 참조 확인.
			Set<String> foreignKeys = new HashSet<>();
			try (ResultSet keys = metadata.getImportedKeys(null, "PUBLIC", "RESERVATIONS")) {
				while (keys.next()) {
					foreignKeys.add(keys.getString("FKCOLUMN_NAME") + "->" + keys.getString("PKTABLE_NAME"));
				}
			}
			assertEquals(Set.of("USER_ID->USERS", "RESOURCE_ID->RESOURCES", "NO_SHOW_CORRECTED_BY_ID->USERS"),
					foreignKeys);
		}
	}

	// 엔티티 관계 및 한국 시간 기준 생성 시각 검증.
	@Test
	void persistsRelationshipsAndKoreaTimestamps() {
		User user = new User("user@example.com", "encoded-password", "User", "Team", Role.USER);
		Resource resource = Resource.builder()
				.name("Room A")
				.type(ResourceType.ROOM)
				.status(ResourceStatus.AVAILABLE)
				.location("Floor 3")
				.build();
		LocalDateTime start = LocalDateTime.of(2026, 12, 10, 10, 0);
		Reservation reservation = new Reservation(user, resource, start, start.plusHours(1), "Meeting",
				ReservationStatus.APPROVED);
		entityManager.persist(user);
		entityManager.persist(resource);
		entityManager.persist(reservation);
		entityManager.flush();
		entityManager.clear();

		Reservation saved = entityManager.find(Reservation.class, reservation.getId());
		assertEquals(user.getId(), saved.getUser().getId());
		assertEquals(resource.getId(), saved.getResource().getId());
		assertEquals(ReservationStatus.APPROVED, saved.getStatus());
		assertFalse(saved.getResource().isDeleted());
		LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
		assertTrue(Duration.between(saved.getCreatedAt(), now).abs().toSeconds() < 10);
		assertEquals(saved.getCreatedAt(), saved.getUpdatedAt());
	}

	// 사용자·자원 고유 제약 및 예약 외래 키 제약 검증.
	@Test
	void enforcesUniquenessAndReservationForeignKeys() {
		User user = new User("unique@example.com", "encoded-password", "User", "Team", Role.USER);
		Resource resource = Resource.builder()
				.name("Projector")
				.type(ResourceType.EQUIPMENT)
				.status(ResourceStatus.AVAILABLE)
				.location("Floor 3")
				.serialNumber("SERIAL-1")
				.build();
		entityManager.persist(user);
		entityManager.persist(resource);
		entityManager.flush();

		assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
				"insert into users (email, password, name, department, role, created_at, updated_at) "
						+ "values (?, ?, ?, ?, ?, current_timestamp, current_timestamp)",
				"unique@example.com", "encoded-password", "Other", "Team", "USER"));
		assertEquals(1, jdbcTemplate.update(
				"insert into resources (name, type, status, location, serial_number, created_at, updated_at) "
						+ "values (?, ?, ?, ?, ?, current_timestamp, current_timestamp)",
				"Other", "EQUIPMENT", "AVAILABLE", "Floor 3", "SERIAL-2"));
		assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
				"insert into resources (name, type, status, location, serial_number, created_at, updated_at) "
						+ "values (?, ?, ?, ?, ?, current_timestamp, current_timestamp)",
				"Other", "EQUIPMENT", "AVAILABLE", "Floor 3", "SERIAL-1"));
		assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
				"insert into reservations (user_id, resource_id, start_time, end_time, purpose, status, created_at, updated_at) "
						+ "values (?, ?, current_timestamp, current_timestamp, ?, ?, current_timestamp, current_timestamp)",
				-1L, resource.getId(), "Meeting", "APPROVED"));
		assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
				"insert into reservations (user_id, resource_id, start_time, end_time, purpose, status, created_at, updated_at) "
						+ "values (?, ?, current_timestamp, current_timestamp, ?, ?, current_timestamp, current_timestamp)",
				user.getId(), -1L, "Meeting", "APPROVED"));
	}

	private Set<String> columns(DatabaseMetaData metadata, String table) throws SQLException {
		Set<String> columns = new HashSet<>();
		try (ResultSet result = metadata.getColumns(null, "PUBLIC", table, null)) {
			while (result.next()) {
				columns.add(result.getString("COLUMN_NAME"));
			}
		}
		return columns;
	}
}
