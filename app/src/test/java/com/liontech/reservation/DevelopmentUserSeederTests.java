/*
작성자: 최용건
작성일: 2026-12-04
설명: 개발용 계정 및 자원 시드 데이터 통합 테스트
2026-12-07 수정: 시드 데이터 검증 설명 정리
*/
package com.liontech.reservation;

import java.util.Map;
import java.util.stream.Collectors;

import com.liontech.reservation.domain.resource.DevelopmentResourceSeeder;
import com.liontech.reservation.domain.resource.ResourceRepository;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;
import com.liontech.reservation.domain.user.DevelopmentUserSeeder;
import com.liontech.reservation.domain.user.Role;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:seed_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"SEED_PASSWORD=test-password"
})
@Transactional
class DevelopmentUserSeederTests {

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DevelopmentUserSeeder seeder;

	@Autowired
	private ResourceRepository resourceRepository;

	@Autowired
	private DevelopmentResourceSeeder resourceSeeder;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	// 초기 계정 비밀번호 및 기존 계정 보존 검증.
	@Test
	void createsAccountsWithEncodedPasswordsAndPreservesExistingAccounts() {
		Map<String, User> users = userRepository.findAll().stream()
				.collect(Collectors.toMap(User::getEmail, user -> user));
		assertEquals(3, users.size());
		assertEquals(Role.ADMIN, users.get("admin@liontech.co.kr").getRole());
		assertEquals(Role.USER, users.get("user1@liontech.co.kr").getRole());
		assertEquals(Role.USER, users.get("user2@liontech.co.kr").getRole());
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		users.values().forEach(user -> assertTrue(encoder.matches("test-password", user.getPassword())));

		// 기존 계정 보존 및 누락된 계정 재생성 검증.
		jdbcTemplate.update("update users set name = ? where email = ?", "Existing Admin", "admin@liontech.co.kr");
		jdbcTemplate.update("delete from users where email = ?", "user2@liontech.co.kr");
		seeder.run(null);
		assertEquals(3, userRepository.count());
		assertEquals("Existing Admin", jdbcTemplate.queryForObject(
				"select name from users where email = ?", String.class, "admin@liontech.co.kr"));
	}

	// 초기 회의실·장비 수량 및 기존 자원 보존 검증.
	@Test
	void createsThreeRoomsAndThreeAssetsWithoutOverwritingExistingResources() {
		var resources = resourceRepository.findAll();
		assertEquals(6, resources.size());
		assertEquals(3, resources.stream().filter(resource -> resource.getType() == ResourceType.ROOM).count());
		assertEquals(3, resources.stream().filter(resource -> resource.getType() == ResourceType.EQUIPMENT).count());
		assertTrue(resources.stream().allMatch(resource -> resource.getStatus() == ResourceStatus.AVAILABLE));
		assertEquals(3, resources.stream().filter(resource -> resource.getSerialNumber() != null)
				.map(resource -> resource.getSerialNumber()).distinct().count());

		jdbcTemplate.update("update resources set name = ? where serial_number = ?", "Updated laptop", "SEED-LAPTOP-01");
		jdbcTemplate.update("update resources set location = ? where name = ? and type = ?", "Updated room",
				"회의실 A", "ROOM");
		jdbcTemplate.update("delete from resources where serial_number = ?", "SEED-LAPTOP-02");
		resourceSeeder.run(null);

		assertEquals(6, resourceRepository.count());
		assertEquals("Updated laptop", jdbcTemplate.queryForObject(
				"select name from resources where serial_number = ?", String.class, "SEED-LAPTOP-01"));
		assertEquals("Updated room", jdbcTemplate.queryForObject(
				"select location from resources where name = ? and type = ?", String.class, "회의실 A", "ROOM"));
	}
}
