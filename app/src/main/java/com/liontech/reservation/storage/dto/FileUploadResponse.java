/*
작성자: 최용건
작성일: 2026-12-21
설명: 객체 스토리지 파일 업로드 응답 DTO 정의
*/
package com.liontech.reservation.storage.dto;

// 업로드 완료된 버킷·객체 키·미디어 타입·크기 응답 레코드
public record FileUploadResponse(
		String bucket,
		String key,
		String contentType,
		long size
) {
}
