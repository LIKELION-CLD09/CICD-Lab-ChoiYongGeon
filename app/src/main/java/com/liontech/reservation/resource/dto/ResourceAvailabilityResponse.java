/*
작성자: 최용건
작성일: 2026-12-08
설명: 공유 자원의 예약 가능 후보 시간 응답 정의
*/
package com.liontech.reservation.resource.dto;

import java.time.LocalDateTime;
import java.util.List;

// 자원, 예약 길이, 후보 생성 간격 및 예약 가능 시작 시각.
public record ResourceAvailabilityResponse(
		Long resourceId, int durationMinutes, int stepMinutes, List<LocalDateTime> slots) {
}
