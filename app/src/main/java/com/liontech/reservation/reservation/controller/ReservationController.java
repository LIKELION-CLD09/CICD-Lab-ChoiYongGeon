/*
작성자: 최용건
작성일: 2026-12-08
설명: 인증 사용자의 공유 자원 예약 신청 API 제공
2026-12-08 수정: 예약 시간 정밀도 및 연속 예약 조건 문서화
2026-12-08 수정: 본인 예약 목록·상세 조회 및 취소 API 추가
2026-12-08 수정: 공통 오류 응답 스키마 반영
2026-12-08 수정: 내 예약 목록의 자원 ID 검색 조건 추가
2026-12-08 수정: 예약 신청 이용 시간 제한 문서화
2026-12-09 수정: 노쇼 패널티로 제한된 예약 신청 응답 문서화
2026-12-09 수정: 본인 예약의 사용 시작 및 사용 완료 API 추가
2026-12-10 수정: 본인 예약 조회와 사용 처리 주석 보완
*/
package com.liontech.reservation.reservation.controller;

import java.time.LocalDate;

import com.liontech.reservation.auth.security.CustomUserDetails;
import com.liontech.reservation.common.exception.ApiErrorResponse;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import com.liontech.reservation.reservation.dto.ReservationApiResponse;
import com.liontech.reservation.reservation.dto.ReservationApiResponse.PageData;
import com.liontech.reservation.reservation.dto.ReservationDetailResponse;
import com.liontech.reservation.reservation.dto.ReservationRequest;
import com.liontech.reservation.reservation.dto.ReservationResponse;
import com.liontech.reservation.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reservations")
@SecurityRequirement(name = "bearerAuth")
public class ReservationController {

	private final ReservationService reservationService;

	public ReservationController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	// 인증 사용자를 신청자로 지정해 예약 생성.
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "공유 자원 예약 신청",
			description = "예약 시간은 최소 30분, 최대 8시간입니다. 한국 시간 기준 예약 시각의 소수점 이하 최대 6자리를 허용합니다. "
					+ "시간대 표기 없는 현지 시각을 사용하세요. Z가 붙어도 UTC 변환하지 않습니다. "
					+ "기존 예약 종료 시각과 새 예약 시작 시각이 같으면 연속 예약이 가능합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "예약 신청 완료"),
			@ApiResponse(responseCode = "400", description = "입력값 또는 예약 시간 오류",
					content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "자원을 찾을 수 없음",
					content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "자원 이용 불가, 예약 시간 중복 또는 노쇼 패널티로 예약 제한",
					content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ReservationApiResponse<ReservationResponse> create(
			@Valid @RequestBody ReservationRequest request,
			@AuthenticationPrincipal CustomUserDetails userDetails) {
		return ReservationApiResponse.success("예약 신청이 완료되었습니다.", reservationService.create(userDetails, request));
	}

	// 본인의 예약 시작일, 상태 및 페이지 조건 조회.
	@GetMapping("/me")
	@Operation(summary = "내 예약 목록 조회", description = "fromDate와 toDate는 예약 시작일 기준 양 끝 날짜를 포함합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "본인 예약 목록 조회 완료"),
			@ApiResponse(responseCode = "400", description = "검색 조건 오류"),
			@ApiResponse(responseCode = "401", description = "인증 필요")
	})
	public ReservationApiResponse<PageData<ReservationDetailResponse>> listMine(
			@AuthenticationPrincipal CustomUserDetails userDetails,
			@RequestParam(name = "status", required = false) ReservationStatus status,
			@RequestParam(name = "resourceId", required = false) Long resourceId,
			@RequestParam(name = "fromDate", required = false) LocalDate fromDate,
			@RequestParam(name = "toDate", required = false) LocalDate toDate,
			@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "10") int size) {
		return ReservationApiResponse.success("요청이 성공했습니다.",
				PageData.from(reservationService.listMine(userDetails, status, resourceId, fromDate, toDate, page, size)));
	}

	// 인증 사용자의 예약 상세만 조회.
	@GetMapping("/{id}")
	@Operation(summary = "내 예약 상세 조회", description = "타인의 예약 조회 시 403 반환.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "본인 예약 상세 조회 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "타인의 예약"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약")
	})
	public ReservationApiResponse<ReservationDetailResponse> detail(
			@PathVariable("id") Long id, @AuthenticationPrincipal CustomUserDetails userDetails) {
		return ReservationApiResponse.success("요청이 성공했습니다.", reservationService.getMine(id, userDetails));
	}

	// 승인된 본인 예약의 사용 시작 요청.
	@PatchMapping("/{id}/start")
	@Operation(summary = "예약 사용 시작", description = "본인의 APPROVED 예약을 시작 시각부터 30분 경계 직전까지 IN_USE로 전환합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "사용 시작 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "타인의 예약"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "사용 시작 시간 또는 상태 오류")
	})
	public ReservationApiResponse<ReservationDetailResponse> startUse(
			@PathVariable("id") Long id, @AuthenticationPrincipal CustomUserDetails userDetails) {
		return ReservationApiResponse.success("사용이 시작되었습니다.", reservationService.startUse(id, userDetails));
	}

	// 사용 중인 본인 예약의 완료 요청.
	@PatchMapping("/{id}/complete")
	@Operation(summary = "예약 사용 완료", description = "본인의 IN_USE 예약을 RETURNED로 전환합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "사용 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "타인의 예약"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "허용되지 않는 상태")
	})
	public ReservationApiResponse<ReservationDetailResponse> finishUse(
			@PathVariable("id") Long id, @AuthenticationPrincipal CustomUserDetails userDetails) {
		return ReservationApiResponse.success("사용이 완료되었습니다.", reservationService.finishUse(id, userDetails));
	}

	// 본인 예약에 대해 취소 가능 상태와 마감 시각 검증.
	@PatchMapping("/{id}/cancel")
	@Operation(summary = "내 예약 취소", description = "PENDING 또는 APPROVED 예약을 시작 10분 전까지 취소 가능.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "예약 취소 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "타인의 예약"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "취소 마감 또는 허용되지 않는 상태")
	})
	public ReservationApiResponse<ReservationDetailResponse> cancel(
			@PathVariable("id") Long id, @AuthenticationPrincipal CustomUserDetails userDetails) {
		return ReservationApiResponse.success("예약이 취소되었습니다.", reservationService.cancel(id, userDetails));
	}
}
