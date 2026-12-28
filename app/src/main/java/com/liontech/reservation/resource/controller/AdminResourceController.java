/*
작성자: 최용건
작성일: 2026-12-07
설명: 관리자 공유 자원 등록, 수정, 상태 변경 및 비활성화 API 제공
*/
package com.liontech.reservation.resource.controller;

import com.liontech.reservation.resource.dto.ResourceApiResponse;
import com.liontech.reservation.resource.dto.ResourceRequest;
import com.liontech.reservation.resource.dto.ResourceResponse;
import com.liontech.reservation.resource.service.ResourceService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/resources")
@SecurityRequirement(name = "bearerAuth")
public class AdminResourceController {

	private final ResourceService resourceService;

	public AdminResourceController(ResourceService resourceService) {
		this.resourceService = resourceService;
	}

	// 신규 자원 등록 및 201 응답.
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResourceApiResponse<ResourceResponse> create(@Valid @RequestBody ResourceRequest.Create request) {
		return ResourceApiResponse.success("자원이 등록되었습니다.", resourceService.create(request));
	}

	// 자원 유형과 상태를 제외한 정보 수정.
	@PutMapping("/{id}")
	public ResourceApiResponse<ResourceResponse> update(
			@PathVariable("id") Long id, @Valid @RequestBody ResourceRequest.Update request) {
		return ResourceApiResponse.success("자원이 수정되었습니다.", resourceService.update(id, request));
	}

	// 유효 예약 여부를 확인한 자원 상태 변경.
	@PatchMapping("/{id}/status")
	public ResourceApiResponse<ResourceResponse> changeStatus(
			@PathVariable("id") Long id, @Valid @RequestBody ResourceRequest.Status request) {
		return ResourceApiResponse.success("자원 상태가 변경되었습니다.", resourceService.changeStatus(id, request.status()));
	}

	// 자원 이력 보존을 위한 소프트 삭제.
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deactivate(@PathVariable("id") Long id) {
		resourceService.deactivate(id);
	}
}
