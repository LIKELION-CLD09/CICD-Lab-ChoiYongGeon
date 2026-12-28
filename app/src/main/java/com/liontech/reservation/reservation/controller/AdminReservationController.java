/*
작성자: 최용건
작성일: 2026-12-08
설명: 관리자의 예약 승인, 반려, 반납 및 노쇼 API 제공
2026-12-08 수정: 관리자 전체 예약 조건 검색 및 페이징 추가
2026-12-09 수정: 노쇼 3회 누적 시 7일 예약 제한 계약 문서화
2026-12-09 수정: 관리자 노쇼 정정 API 추가
2026-12-09 수정: 노쇼 정정 사유 및 처리 관리자 기록 추가
2026-12-10 수정: 관리자 예약 조회 및 처리 흐름 주석 추가
*/
package com.liontech.reservation.reservation.controller;

import java.time.LocalDate;

import com.liontech.reservation.auth.security.CustomUserDetails;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import com.liontech.reservation.reservation.dto.ReservationApiResponse;
import com.liontech.reservation.reservation.dto.ReservationApiResponse.PageData;
import com.liontech.reservation.reservation.dto.ReservationDetailResponse;
import com.liontech.reservation.reservation.dto.ReservationNoShowCorrectionRequest;
import com.liontech.reservation.reservation.dto.ReservationRejectRequest;
import com.liontech.reservation.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/reservations")
@SecurityRequirement(name = "bearerAuth")
public class AdminReservationController {

	private final ReservationService reservationService;

	public AdminReservationController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	// 전체 예약을 상태, 자원 및 시작일 조건으로 조회.
	@GetMapping
	@Operation(summary = "전체 예약 조건 조회",
			description = "상태, 자원 ID 및 예약 시작일 범위를 기준으로 전체 예약을 조회합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "전체 예약 목록 조회 완료"),
			@ApiResponse(responseCode = "400", description = "검색 조건 오류"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "관리자 권한 필요")
	})
	public ReservationApiResponse<PageData<ReservationDetailResponse>> list(
			@RequestParam(name = "status", required = false) ReservationStatus status,
			@RequestParam(name = "resourceId", required = false) Long resourceId,
			@RequestParam(name = "fromDate", required = false) LocalDate fromDate,
			@RequestParam(name = "toDate", required = false) LocalDate toDate,
			@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "10") int size) {
		return ReservationApiResponse.success("요청이 성공했습니다.",
				PageData.from(reservationService.listAll(status, resourceId, fromDate, toDate, page, size)));
	}

	// 대기 예약을 승인 상태로 전환.
	@PatchMapping("/{id}/approve")
	@Operation(summary = "예약 승인", description = "PENDING 예약을 APPROVED로 전환.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "예약 승인 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "관리자 권한 필요"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "허용되지 않는 상태 전이")
	})
	public ReservationApiResponse<ReservationDetailResponse> approve(@PathVariable("id") Long id) {
		return ReservationApiResponse.success("예약이 승인되었습니다.",
				reservationService.transition(id, ReservationStatus.APPROVED, null));
	}

	// 반려 사유를 검증한 뒤 대기 예약 반려.
	@PatchMapping("/{id}/reject")
	@Operation(summary = "예약 반려", description = "PENDING 예약을 반려하며 반려 사유 필수.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "예약 반려 완료"),
			@ApiResponse(responseCode = "400", description = "반려 사유 입력 오류"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "관리자 권한 필요"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "허용되지 않는 상태 전이")
	})
	public ReservationApiResponse<ReservationDetailResponse> reject(
			@PathVariable("id") Long id, @Valid @RequestBody ReservationRejectRequest request) {
		return ReservationApiResponse.success("예약이 반려되었습니다.",
				reservationService.transition(id, ReservationStatus.REJECTED, request.rejectReason()));
	}

	// 승인 예약에 대한 관리자 반납 완료 처리.
	@PatchMapping("/{id}/return")
	@Operation(summary = "예약 반납 완료", description = "APPROVED 예약을 RETURNED로 전환.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "예약 반납 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "관리자 권한 필요"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "허용되지 않는 상태 전이")
	})
	public ReservationApiResponse<ReservationDetailResponse> completeReturn(@PathVariable("id") Long id) {
		return ReservationApiResponse.success("반납이 완료되었습니다.",
				reservationService.transition(id, ReservationStatus.RETURNED, null));
	}

	// 승인 예약을 노쇼 처리하고 누적 제한 정책 적용.
	@PatchMapping("/{id}/no-show")
	@Operation(summary = "예약 노쇼 처리",
			description = "APPROVED 예약을 NO_SHOW로 전환합니다. 사용자 누적 노쇼 횟수가 3의 배수에 도달하면 7일간 신규 예약을 제한합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "예약 노쇼 처리 완료"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "관리자 권한 필요"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "허용되지 않는 상태 전이")
	})
	public ReservationApiResponse<ReservationDetailResponse> noShow(@PathVariable("id") Long id) {
		return ReservationApiResponse.success("노쇼 처리되었습니다.",
				reservationService.transition(id, ReservationStatus.NO_SHOW, null));
	}

	// 정정 사유와 인증된 관리자를 전달해 노쇼 기록 정정.
	@PatchMapping("/{id}/correct-no-show")
	@Operation(summary = "노쇼 정정",
				description = "정정 사유와 관리자, 처리 시각을 기록하고 NO_SHOW 예약을 RETURNED로 정정한 뒤 남은 노쇼 기록으로 예약 제한을 재계산합니다.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "노쇼 정정 완료"),
			@ApiResponse(responseCode = "400", description = "정정 사유 입력 오류"),
			@ApiResponse(responseCode = "401", description = "인증 필요"),
			@ApiResponse(responseCode = "403", description = "관리자 권한 필요"),
			@ApiResponse(responseCode = "404", description = "존재하지 않는 예약"),
			@ApiResponse(responseCode = "409", description = "허용되지 않는 상태")
	})
	public ReservationApiResponse<ReservationDetailResponse> correctNoShow(
				@PathVariable("id") Long id, @Valid @RequestBody ReservationNoShowCorrectionRequest request,
				@AuthenticationPrincipal CustomUserDetails userDetails) {
			return ReservationApiResponse.success("노쇼가 정정되었습니다.",
					reservationService.correctNoShow(id, request.correctionReason(), userDetails.getUser()));
	}
}
