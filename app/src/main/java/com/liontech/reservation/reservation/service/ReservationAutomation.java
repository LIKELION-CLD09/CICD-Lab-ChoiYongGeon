/*
작성자: 최용건
작성일: 2026-12-09
설명: 기한이 지난 승인 예약의 노쇼 자동 처리
2026-12-10 수정: 자동 노쇼 처리 범위와 실패 격리 설명 추가
*/
package com.liontech.reservation.reservation.service;

import java.time.LocalDateTime;
import java.time.ZoneId;

import com.liontech.reservation.domain.reservation.ReservationRepository;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationAutomation {

	private static final Logger log = LoggerFactory.getLogger(ReservationAutomation.class);
	private static final ZoneId KOREA_TIME_ZONE = ZoneId.of("Asia/Seoul");
	private final ReservationRepository reservations;
	private final ReservationService reservationService;
	private final LocalDateTime activation;

	public ReservationAutomation(ReservationRepository reservations, ReservationService reservationService,
			@Value("${RESERVATION_AUTOMATION_START_AT}") LocalDateTime activation) {
		this.reservations = reservations;
		this.reservationService = reservationService;
		this.activation = activation;
	}

	// 활성화 시각 이후 예약 중 시작 후 30분이 지난 승인 예약을 주기적으로 확인.
	@Scheduled(fixedDelay = 30000, initialDelayString = "${reservation.automation.initial-delay-ms:1000}")
	public void processNoShows() {
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE);
		for (Long id : reservations.findIdsDueForNoShow(ReservationStatus.APPROVED, now.minusMinutes(30), activation)) {
			try {
				reservationService.markNoShowIfDue(id, LocalDateTime.now(KOREA_TIME_ZONE));
			} catch (RuntimeException exception) {
				// 개별 예약 처리 실패를 기록하고 나머지 예약의 처리 계속.
				log.error("예약 {} 자동 노쇼 처리 실패", id, exception);
			}
		}
	}
}
