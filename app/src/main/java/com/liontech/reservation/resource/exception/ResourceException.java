/*
작성자: 최용건
작성일: 2026-12-07
설명: 자원 관리 중 발생한 도메인 오류와 HTTP 상태 전달
*/
package com.liontech.reservation.resource.exception;

import org.springframework.http.HttpStatus;

// 자원 오류의 HTTP 상태, 코드 및 메시지 보관.
public class ResourceException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	public ResourceException(HttpStatus status, String code, String message) {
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
