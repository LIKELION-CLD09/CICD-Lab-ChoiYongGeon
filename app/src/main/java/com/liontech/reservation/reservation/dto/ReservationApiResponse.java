/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 API의 공통 성공 및 오류 응답 정의
2026-12-08 수정: 예약 목록 페이지 응답 추가
2026-12-08 수정: 오류 응답을 공통 형식으로 이관
*/
package com.liontech.reservation.reservation.dto;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.data.domain.Page;

// 예약 API 응답과 한국 시간 기준 생성 시각.
public record ReservationApiResponse<T>(
		boolean success, String code, String message, T data, LocalDateTime timestamp) {

	public static <T> ReservationApiResponse<T> success(String message, T data) {
		return new ReservationApiResponse<>(true, "SUCCESS", message, data, now());
	}

	private static LocalDateTime now() {
		return LocalDateTime.now(ZoneId.of("Asia/Seoul"));
	}

	public record PageData<T>(List<T> content, long totalElements, int totalPages, int number, int size) {
		public static <T> PageData<T> from(Page<T> page) {
			return new PageData<>(page.getContent(), page.getTotalElements(), page.getTotalPages(),
					page.getNumber(), page.getSize());
		}
	}
}
