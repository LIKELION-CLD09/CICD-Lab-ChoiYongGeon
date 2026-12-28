/*
작성자: 최용건
작성일: 2026-12-08
설명: API 오류의 공통 JSON 응답 정보 정의
*/
package com.liontech.reservation.common.exception;

import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.http.HttpStatusCode;

// HTTP 상태와 도메인 오류 코드를 함께 전달.
public record ApiErrorResponse(
		boolean success, int status, String code, String message, Object data, LocalDateTime timestamp) {

	public static ApiErrorResponse of(HttpStatusCode status, String code, String message) {
		return new ApiErrorResponse(false, status.value(), code, message, null,
				LocalDateTime.now(ZoneId.of("Asia/Seoul")));
	}
}
