/*
작성자: 최용건
작성일: 2026-12-21
설명: 객체 스토리지(MinIO/S3) 연동 및 검증 예외 정의
*/
package com.liontech.reservation.storage.exception;

import org.springframework.http.HttpStatus;

// HTTP 상태와 오류 코드를 포함하는 객체 스토리지 예외 클래스
public class StorageException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	// 상태 코드·오류 코드·메시지 기반 예외 생성자
	public StorageException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	// 원인 예외 포함 생성자
	public StorageException(HttpStatus status, String code, String message, Throwable cause) {
		super(message, cause);
		this.status = status;
		this.code = code;
	}

	// HTTP 상태 코드 반환
	public HttpStatus getStatus() {
		return status;
	}

	// 애플리케이션 오류 코드 반환
	public String getCode() {
		return code;
	}
}
