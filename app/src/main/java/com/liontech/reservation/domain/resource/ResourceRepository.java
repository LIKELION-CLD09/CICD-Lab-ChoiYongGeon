/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 가능한 공유 자원 정보, 유형 및 상태 정의
2026-12-07 수정: 활성 자원 검색 및 시리얼 번호 중복 확인 기능 추가
2026-12-08 수정: 예약 신청·상태 변경의 자원별 비관적 잠금 추가
*/
package com.liontech.reservation.domain.resource;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// 자원 저장, 동적 검색 및 고유 번호 중복 조회.
public interface ResourceRepository extends JpaRepository<Resource, Long>, JpaSpecificationExecutor<Resource> {
	boolean existsByNameAndType(String name, ResourceType type);

	boolean existsBySerialNumber(String serialNumber);

	boolean existsBySerialNumberAndIdNot(String serialNumber, Long id);

	// 소프트 삭제되지 않은 자원만 상세 조회.
	Optional<Resource> findByIdAndDeletedFalse(Long id);

	// 예약 신청 및 상태 변경을 자원별로 직렬화.
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select resource from Resource resource where resource.id = :id and resource.deleted = false")
	Optional<Resource> findActiveForUpdate(@Param("id") Long id);
}
