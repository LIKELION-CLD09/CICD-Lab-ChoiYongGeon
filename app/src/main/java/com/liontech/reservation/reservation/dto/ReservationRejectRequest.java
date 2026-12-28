/*
작성자: 최용건
작성일: 2026-12-08
설명: 관리자 예약 반려 사유 입력 검증
2026-12-10 수정: 반려 요청의 필수 사유 설명 추가
*/
package com.liontech.reservation.reservation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 예약 반려 시 공백이 아닌 255자 이하의 사유 입력.
public record ReservationRejectRequest(@NotBlank @Size(max = 255) String rejectReason) {
}
