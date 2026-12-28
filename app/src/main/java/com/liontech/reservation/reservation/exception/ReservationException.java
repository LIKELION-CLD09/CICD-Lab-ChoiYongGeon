/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 도메인 오류의 HTTP 상태 및 코드 전달
*/
package com.liontech.reservation.reservation.exception;

import org.springframework.http.HttpStatus;

// 예약 규칙 위반과 응답 상태를 함께 보관.
public class ReservationException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	public ReservationException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}
}
