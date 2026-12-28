/*
작성자: 최용건
작성일: 2026-12-04
설명: 공유 자원의 예약 정보 및 상태 정의
2026-12-07 수정: 예약 상태 설명 보완
2026-12-09 수정: 사용자가 시작한 예약의 사용 중 상태 추가
*/
package com.liontech.reservation.domain.reservation;

// 예약 신청부터 완료 또는 취소까지의 생애주기 상태.
public enum ReservationStatus {
	PENDING,
	APPROVED,
	IN_USE,
	CANCELED,
	REJECTED,
	RETURNED,
	NO_SHOW
}
