/*
작성자: 최용건
작성일: 2026-12-09
설명: 예약 관리 애플리케이션 통합 테스트 사용 시작과 자동 노쇼 처리 간 상태 변경 경쟁 검증
*/
package com.liontech.reservation;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.liontech.reservation.auth.security.CustomUserDetails;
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
import com.liontech.reservation.reservation.exception.ReservationException;
import com.liontech.reservation.reservation.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:automation_concurrency;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"app.seed.enabled=false",
		"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
		"jwt.expiration-millis=3600000"
})
class ReservationAutomationConcurrencyTests {

	// 테스트용 사용자·자원·예약 저장소 및 예약 서비스 주입
	@Autowired private UserRepository users;
	@Autowired private ResourceRepository resources;
	@Autowired private ReservationRepository reservations;
	@Autowired private ReservationService reservationService;

	// 사용 시작 요청과 자동 노쇼 배치 간 동시 실행 시 단일 상태 전이만 허용되는지 검증
	@Test
	void checkInAndNoShowCannotBothChangeTheReservation() throws Exception {
		// 테스트용 사용자, 자원 및 승인된 예약 데이터 생성
		User user = users.save(new User("race@example.test", "password", "User", "Team", Role.USER));
		Resource resource = resources.save(Resource.builder().name("Room").type(ResourceType.ROOM)
				.status(ResourceStatus.AVAILABLE).location("Floor").build());
		LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
		Reservation reservation = reservations.save(new Reservation(user, resource, now.minusMinutes(1),
				now.plusHours(1), "Meeting", ReservationStatus.APPROVED));
		// 두 스레드의 동시 출발을 맞추기 위한 래치 초기화
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			// 스레드 1: 사용자 사용 시작(체크인) 요청 실행
			var checkIn = executor.submit(() -> {
				ready.countDown();
				if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
				try {
					reservationService.startUse(reservation.getId(), new CustomUserDetails(user));
					return true;
				} catch (ReservationException exception) {
					assertEquals("R006", exception.getCode());
					return false;
				}
			});
			// 스레드 2: 기준 시각 경과에 따른 자동 노쇼 처리 실행
			var noShow = executor.submit(() -> {
				ready.countDown();
				if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
				reservationService.markNoShowIfDue(reservation.getId(), now.plusMinutes(31));
				return null;
			});
			// 두 스레드 준비 완료 대기 후 동시 실행 신호 전달
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();
			boolean checkInSucceeded = checkIn.get(10, TimeUnit.SECONDS);
			noShow.get(10, TimeUnit.SECONDS);
			// 최종 예약 상태(IN_USE 또는 NO_SHOW) 및 사용자 노쇼 건수 일관성 검증
			ReservationStatus finalStatus = reservations.findById(reservation.getId()).orElseThrow().getStatus();
			assertEquals(checkInSucceeded ? ReservationStatus.IN_USE : ReservationStatus.NO_SHOW, finalStatus);
			assertEquals(checkInSucceeded ? 0 : 1,
					reservations.countByUser_IdAndStatus(user.getId(), ReservationStatus.NO_SHOW));
		} finally {
			start.countDown();
		}
	}
}
