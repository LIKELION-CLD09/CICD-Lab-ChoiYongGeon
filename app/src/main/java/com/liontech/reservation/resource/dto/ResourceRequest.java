/*
작성자: 최용건
작성일: 2026-12-07
설명: 자원 등록, 정보 수정 및 상태 변경 요청 검증
*/
package com.liontech.reservation.resource.dto;

import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ResourceRequest {

	private ResourceRequest() {
	}

	// 자원 유형과 공통·유형별 속성의 등록 입력 및 유효성 검사.
	public record Create(
			@NotBlank @Size(max = 100) String name,
			@NotNull ResourceType type,
			@NotBlank @Size(max = 100) String location,
			String description,
			@Min(0) Integer capacity,
			@Size(max = 255) String amenities,
			@Size(max = 50) String category,
			@Size(max = 100) String modelName,
			@Size(max = 100) String serialNumber) {
	}

	// 변경 가능한 자원 정보의 전체 입력 및 유효성 검사.
	public record Update(
			@NotBlank @Size(max = 100) String name,
			@NotBlank @Size(max = 100) String location,
			String description,
			@Min(0) Integer capacity,
			@Size(max = 255) String amenities,
			@Size(max = 50) String category,
			@Size(max = 100) String modelName,
			@Size(max = 100) String serialNumber) {
	}

	// 변경할 자원 상태의 필수 입력.
	public record Status(@NotNull ResourceStatus status) {
	}
}
