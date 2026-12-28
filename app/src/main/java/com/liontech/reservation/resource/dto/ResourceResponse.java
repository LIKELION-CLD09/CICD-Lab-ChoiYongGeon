/*
작성자: 최용건
작성일: 2026-12-07
설명: 회의실과 장비의 공통 및 유형별 응답 정보 제공
*/
package com.liontech.reservation.resource.dto;

import com.liontech.reservation.domain.resource.Resource;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;

// 자원 엔티티의 공개 상세 정보 전달.
public record ResourceResponse(
		Long id, String name, ResourceType type, ResourceStatus status, String location, String description,
		Integer capacity, String amenities, String category, String modelName, String serialNumber) {

	public static ResourceResponse from(Resource resource) {
		return new ResourceResponse(resource.getId(), resource.getName(), resource.getType(), resource.getStatus(),
				resource.getLocation(), resource.getDescription(), resource.getCapacity(), resource.getAmenities(),
				resource.getCategory(), resource.getModelName(), resource.getSerialNumber());
	}
}
