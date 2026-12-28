/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 가능한 공유 자원 정보, 유형 및 상태 정의
2026-12-07 수정: 자원 정보·상태 변경 및 소프트 삭제 기능 추가
*/
package com.liontech.reservation.domain.resource;

import java.time.LocalDateTime;

import com.liontech.reservation.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "resources")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Resource extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 20)
	private ResourceType type;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 20)
	private ResourceStatus status;

	@Column(nullable = false, length = 100)
	private String location;

	@Column(columnDefinition = "text")
	private String description;

	private Integer capacity;

	@Column(length = 255)
	private String amenities;

	@Column(length = 50)
	private String category;

	@Column(name = "model_name", length = 100)
	private String modelName;

	@Column(name = "serial_number", unique = true, length = 100)
	private String serialNumber;

	// 삭제 여부와 삭제 시각 보관을 위한 논리 삭제 필드.
	@Column(name = "is_deleted", nullable = false)
	@ColumnDefault("false")
	private boolean deleted;

	@Column(name = "deleted_at", columnDefinition = "datetime")
	private LocalDateTime deletedAt;

	@Builder
	public Resource(String name, ResourceType type, ResourceStatus status, String location, String description,
			Integer capacity, String amenities, String category, String modelName, String serialNumber) {
		this.name = name;
		this.type = type;
		this.status = status;
		this.location = location;
		this.description = description;
		this.capacity = capacity;
		this.amenities = amenities;
		this.category = category;
		this.modelName = modelName;
		this.serialNumber = serialNumber;
	}

	// 자원 유형과 상태를 유지한 정보 변경.
	public void update(String name, String location, String description, Integer capacity, String amenities,
			String category, String modelName, String serialNumber) {
		this.name = name;
		this.location = location;
		this.description = description;
		this.capacity = capacity;
		this.amenities = amenities;
		this.category = category;
		this.modelName = modelName;
		this.serialNumber = serialNumber;
	}

	// 자원 사용 가능 상태 변경.
	public void changeStatus(ResourceStatus status) {
		this.status = status;
	}

	// 예약 이력 보존을 위한 비활성화 및 삭제 시각 기록.
	public void deactivate(LocalDateTime deletedAt) {
		this.deleted = true;
		this.deletedAt = deletedAt;
	}
}
