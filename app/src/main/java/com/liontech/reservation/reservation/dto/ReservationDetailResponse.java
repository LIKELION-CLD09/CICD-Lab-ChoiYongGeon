/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 상세 조회 및 상태 변경 응답 제공
2026-12-09 수정: 노쇼 정정 감사 정보 응답 추가
2026-12-10 수정: 예약 상세 응답의 정정 정보 설명 추가
*/
package com.liontech.reservation.reservation.dto;

import java.time.LocalDateTime;

import com.liontech.reservation.domain.reservation.Reservation;
import com.liontech.reservation.domain.reservation.ReservationStatus;

// 예약 소유자·자원과 노쇼 정정 감사 정보를 함께 전달.
public record ReservationDetailResponse(
		Long id, Long userId, String userName, Long resourceId, String resourceName,
		LocalDateTime startTime, LocalDateTime endTime, String purpose, ReservationStatus status,
		String rejectReason, String noShowCorrectionReason, LocalDateTime noShowCorrectedAt,
		String noShowCorrectedByName) {

	public static ReservationDetailResponse from(Reservation reservation) {
		// 정정 이력이 없는 예약은 처리 관리자 이름을 null로 반환.
		return new ReservationDetailResponse(reservation.getId(), reservation.getUser().getId(),
				reservation.getUser().getName(), reservation.getResource().getId(),
				reservation.getResource().getName(), reservation.getStartTime(), reservation.getEndTime(),
				reservation.getPurpose(), reservation.getStatus(), reservation.getRejectReason(),
				reservation.getNoShowCorrectionReason(), reservation.getNoShowCorrectedAt(),
				reservation.getNoShowCorrectedBy() == null ? null : reservation.getNoShowCorrectedBy().getName());
	}
}
