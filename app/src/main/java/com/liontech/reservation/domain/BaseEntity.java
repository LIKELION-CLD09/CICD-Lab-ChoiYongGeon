/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 관리 도메인 공통 엔티티 제공
2026-12-07 수정: 공통 타임스탬프 설명 정리
*/
package com.liontech.reservation.domain;

import java.time.LocalDateTime;
import java.time.ZoneId;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import lombok.Getter;

@Getter
@MappedSuperclass
public abstract class BaseEntity {

	private static final ZoneId KOREA_TIME_ZONE = ZoneId.of("Asia/Seoul");

	// 최초 저장 이후 생성 시각 변경 금지.
	@Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime")
	private LocalDateTime createdAt;

	@Column(name = "updated_at", nullable = false, columnDefinition = "datetime")
	private LocalDateTime updatedAt;

	@PrePersist
	protected void onCreate() {
		// 데이터베이스 생성·수정 시각의 한국 시간 기준 설정.
		createdAt = LocalDateTime.now(KOREA_TIME_ZONE);
		updatedAt = createdAt;
	}

	// 엔티티 수정 시 한국 시간 기준 갱신 시각 설정.
	@PreUpdate
	protected void onUpdate() {
		updatedAt = LocalDateTime.now(KOREA_TIME_ZONE);
	}
}
