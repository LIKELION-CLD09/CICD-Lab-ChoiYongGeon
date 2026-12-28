/*
작성자: 최용건
작성일: 2026-12-21
설명: 객체 스토리지 파일 목록 항목 응답 DTO 정의
*/
package com.liontech.reservation.storage.dto;

import java.time.Instant;

// 버킷 내 객체 키·크기·최종 수정 시각 응답 레코드
public record FileItemResponse(
		String key,
		long size,
		Instant lastModified
) {
}
