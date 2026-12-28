/*
작성자: 최용건
작성일: 2026-12-07
설명: 자원에 연결된 유효 예약 존재 여부 조회
2026-12-08 수정: 겹치는 예약 시간대 조회 기능 추가
2026-12-08 수정: 예약 상태 전이 잠금 및 사용자별 검색 지원
2026-12-08 수정: 예약 가능 조회용 겹침 예약 목록 조회 추가
2026-12-09 수정: 사용자별 노쇼 누적 횟수 조회 추가
2026-12-09 수정: 자동 처리 대상과 노쇼 정정용 처리 시각 조회 추가
2026-12-10 수정: 자동 노쇼 조회 및 패널티 재계산 기준 설명 추가
*/
package com.liontech.reservation.domain.reservation;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, Long>, JpaSpecificationExecutor<Reservation> {

	// 자원, 예약 상태 및 종료 시각을 기준으로 유효 예약 존재 확인.
	boolean existsByResourceIdAndStatusInAndEndTimeAfter(
			Long resourceId, Collection<ReservationStatus> statuses, LocalDateTime time);

	// 요청 구간과 겹치는 미취소 예약 확인 (끝·시작이 맞닿는 구간은 제외).
	boolean existsByResourceIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
			Long resourceId, Collection<ReservationStatus> statuses, LocalDateTime endTime, LocalDateTime startTime);

	// 지정 구간과 겹치는 예약 상태 조회.
	List<Reservation> findByResourceIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
			Long resourceId, Collection<ReservationStatus> statuses, LocalDateTime endTime, LocalDateTime startTime);

	long countByUser_IdAndStatus(Long userId, ReservationStatus status);

	// 자동 처리 활성화 시각 이후 시작하고 노쇼 마감에 도달한 예약 조회.
	@Query("select reservation.id from Reservation reservation where reservation.status = :status "
			+ "and reservation.startTime >= :activation and reservation.startTime <= :deadline order by reservation.id")
	List<Long> findIdsDueForNoShow(@Param("status") ReservationStatus status,
			@Param("deadline") LocalDateTime deadline, @Param("activation") LocalDateTime activation);

	// 정정 후 남은 노쇼를 처리 시각순으로 조회하며 기존 기록은 수정 시각 사용.
	@Query("select coalesce(reservation.noShowAt, reservation.updatedAt) from Reservation reservation "
			+ "where reservation.user.id = :userId and reservation.status = :status "
			+ "order by coalesce(reservation.noShowAt, reservation.updatedAt), reservation.id")
	List<LocalDateTime> findNoShowTimes(@Param("userId") Long userId, @Param("status") ReservationStatus status);

	// 동시 상태 전이 시 최신 상태를 잠금 조회.
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select reservation from Reservation reservation where reservation.id = :id")
	Optional<Reservation> findForUpdate(@Param("id") Long id);
}
