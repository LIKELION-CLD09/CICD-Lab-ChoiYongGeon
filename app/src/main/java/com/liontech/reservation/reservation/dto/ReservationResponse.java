/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 신청 결과의 공개 응답 정보 제공
*/
package com.liontech.reservation.reservation.dto;

import java.time.LocalDateTime;

import com.liontech.reservation.domain.reservation.Reservation;
import com.liontech.reservation.domain.reservation.ReservationStatus;

// 새 예약의 식별자, 자원 및 신청 내용 전달.
public record ReservationResponse(
		Long id, Long resourceId, LocalDateTime startTime, LocalDateTime endTime, String purpose,
		ReservationStatus status) {

	public static ReservationResponse from(Reservation reservation) {
		return new ReservationResponse(reservation.getId(), reservation.getResource().getId(),
				reservation.getStartTime(), reservation.getEndTime(), reservation.getPurpose(),
				reservation.getStatus());
	}
}
