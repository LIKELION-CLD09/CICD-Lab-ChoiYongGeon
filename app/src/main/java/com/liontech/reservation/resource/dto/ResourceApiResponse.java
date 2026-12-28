/*
작성자: 최용건
작성일: 2026-12-07
설명: 자원 API의 성공, 오류 및 페이지 응답 구조 정의
2026-12-08 수정: 오류 응답을 공통 형식으로 이관
*/
package com.liontech.reservation.resource.dto;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.data.domain.Page;

// 자원 API 공통 응답 및 한국 시간 기준 응답 시각.
public record ResourceApiResponse<T>(boolean success, String code, String message, T data, LocalDateTime timestamp) {

	public static <T> ResourceApiResponse<T> success(String message, T data) {
		return new ResourceApiResponse<>(true, "SUCCESS", message, data, now());
	}

	private static LocalDateTime now() {
		return LocalDateTime.now(ZoneId.of("Asia/Seoul"));
	}

	// 목록 내용과 페이지 정보 전달.
	public record PageData<T>(List<T> content, long totalElements, int totalPages, int number, int size) {
		public static <T> PageData<T> from(Page<T> page) {
			return new PageData<>(page.getContent(), page.getTotalElements(), page.getTotalPages(),
					page.getNumber(), page.getSize());
		}
	}
}
