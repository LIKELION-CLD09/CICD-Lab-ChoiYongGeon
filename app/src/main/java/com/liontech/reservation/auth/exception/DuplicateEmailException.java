/*
작성자: 최용건
작성일: 2026-12-07
설명: 중복 이메일 가입 시 발생하는 도메인 예외 정의
*/
package com.liontech.reservation.auth.exception;

// 이미 등록된 이메일에 대한 가입 시도 식별.
public class DuplicateEmailException extends RuntimeException {

	public DuplicateEmailException(String email) {
		super("이미 사용 중인 이메일입니다: " + email);
	}
}
