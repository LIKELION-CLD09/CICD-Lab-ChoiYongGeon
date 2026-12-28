/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 가능한 공유 자원 정보, 유형 및 상태 정의
2026-12-07 수정: 자원 상태 설명 보완
*/
package com.liontech.reservation.domain.resource;

// 사용 가능, 점검 중, 사용 불가 상태.
public enum ResourceStatus {
	AVAILABLE,
	MAINTENANCE,
	UNAVAILABLE
}
