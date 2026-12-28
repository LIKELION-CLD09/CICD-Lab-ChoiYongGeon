/*
작성자: 최용건
작성일: 2026-12-07
설명: 인증된 사용자의 공유 자원 목록 및 상세 조회 제공
2026-12-08 수정: 예약 가능 후보 조회 API 추가
*/
package com.liontech.reservation.resource.controller;

import java.time.LocalDateTime;

import com.liontech.reservation.common.exception.ApiErrorResponse;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;
import com.liontech.reservation.resource.dto.ResourceApiResponse;
import com.liontech.reservation.resource.dto.ResourceApiResponse.PageData;
import com.liontech.reservation.resource.dto.ResourceAvailabilityResponse;
import com.liontech.reservation.resource.dto.ResourceResponse;
import com.liontech.reservation.resource.service.ResourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/resources")
@SecurityRequirement(name = "bearerAuth")
public class ResourceController {

	private final ResourceService resourceService;

	public ResourceController(ResourceService resourceService) {
		this.resourceService = resourceService;
	}

	// 유형, 상태, 수용 인원 및 키워드 기반 페이지 조회.
	@GetMapping
	public ResourceApiResponse<PageData<ResourceResponse>> list(
			@RequestParam(name = "type", required = false) ResourceType type,
			@RequestParam(name = "status", required = false) ResourceStatus status,
			@RequestParam(name = "minCapacity", required = false) Integer minCapacity,
			@RequestParam(name = "keyword", required = false) String keyword,
			@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "10") int size) {
		return ResourceApiResponse.success("요청이 성공했습니다.",
				PageData.from(resourceService.search(type, status, minCapacity, keyword, page, size)));
	}

	// 활성 자원의 상세 정보 조회.
	@GetMapping("/{id}")
	public ResourceApiResponse<ResourceResponse> detail(@PathVariable("id") Long id) {
		return ResourceApiResponse.success("요청이 성공했습니다.", resourceService.get(id));
	}

	// 지정 기간 내 자원의 예약 가능 후보 시각 조회.
	@GetMapping("/{id}/availability")
	@Operation(summary = "공유 자원 예약 가능 후보 조회",
			description = "KST 현지 시각 기준 조회. 후보는 from부터 stepMinutes 간격이며 각 예약은 durationMinutes 길이. "
					+ "예약 생성 전 최신 가능 여부 재검증 필요.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "예약 가능 후보 조회 완료"),
			@ApiResponse(responseCode = "400", description = "조회 조건 오류",
					content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "401", description = "인증 필요",
					content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "자원을 찾을 수 없음",
					content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ResourceApiResponse<ResourceAvailabilityResponse> availability(
			@PathVariable("id") Long id,
			@RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
			@RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
			@RequestParam("durationMinutes") int durationMinutes,
			@RequestParam(name = "stepMinutes", defaultValue = "30") int stepMinutes) {
		return ResourceApiResponse.success("예약 가능 후보 조회가 완료되었습니다.",
				resourceService.availability(id, from, to, durationMinutes, stepMinutes));
	}
}
