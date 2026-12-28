/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 신청 API 입력값과 기본 검증 정의
*/
package com.liontech.reservation.reservation.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// 예약 자원, 이용 시간 및 목적 입력값.
public record ReservationRequest(
		@NotNull @Positive Long resourceId,
		@NotNull LocalDateTime startTime,
		@NotNull LocalDateTime endTime,
		@NotBlank @Size(max = 255) String purpose) {
}
