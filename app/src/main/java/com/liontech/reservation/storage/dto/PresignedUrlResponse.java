/*
작성자: 최용건
작성일: 2026-12-21
설명: 객체 스토리지 Presigned 다운로드 URL 응답 DTO 정의
*/
package com.liontech.reservation.storage.dto;

// 발급된 Presigned URL·대상 버킷·객체 키·유효 시간 응답 레코드
public record PresignedUrlResponse(
		String bucket,
		String key,
		String url,
		long expiresInSeconds
) {
}
