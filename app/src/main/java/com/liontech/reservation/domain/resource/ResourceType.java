/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 가능한 공유 자원 정보, 유형 및 상태 정의
2026-12-07 수정: 자원 유형 설명 보완
*/
package com.liontech.reservation.domain.resource;

// 회의실과 공용 장비 구분.
public enum ResourceType {
	ROOM,
	EQUIPMENT
}
