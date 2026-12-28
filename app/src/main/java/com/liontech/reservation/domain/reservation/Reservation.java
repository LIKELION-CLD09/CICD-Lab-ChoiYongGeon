/*
작성자: 최용건
작성일: 2026-12-04
설명: 공유 자원의 예약 정보 및 상태 정의
2026-12-07 수정: 예약 관계 및 상태 저장 설명 정리
2026-12-08 수정: 예약 시작·종료 시각을 마이크로초 정밀도로 저장
2026-12-08 수정: 예약 상태·반려 사유 변경 및 취소 마감 확인 기능 추가
2026-12-09 수정: 사용 시작 및 노쇼 처리 시각 기록
2026-12-09 수정: 노쇼 정정 사유, 처리 시각 및 관리자 기록 추가
2026-12-10 수정: 예약 사용·노쇼 및 시간 경계 설명 추가
*/
package com.liontech.reservation.domain.reservation;

import java.time.LocalDateTime;
import java.time.Duration;

import com.liontech.reservation.domain.BaseEntity;
import com.liontech.reservation.domain.resource.Resource;
import com.liontech.reservation.domain.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "reservations")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reservation extends BaseEntity {

	private static final Duration CHECK_IN_GRACE = Duration.ofMinutes(30);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// 필수 사용자·자원 참조 및 연관 데이터 지연 조회.
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "resource_id", nullable = false)
	private Resource resource;

	@Column(name = "start_time", nullable = false, columnDefinition = "datetime(6)")
	private LocalDateTime startTime;

	@Column(name = "end_time", nullable = false, columnDefinition = "datetime(6)")
	private LocalDateTime endTime;

	@Column(nullable = false, length = 255)
	private String purpose;

	// enum 순서 변경과 무관한 상태 이름 문자열 저장.
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 20)
	private ReservationStatus status;

	@Column(name = "reject_reason", length = 255)
	private String rejectReason;

	@Column(name = "no_show_at", columnDefinition = "datetime(6)")
	private LocalDateTime noShowAt;

	@Column(name = "use_started_at", columnDefinition = "datetime(6)")
	private LocalDateTime useStartedAt;

	@Column(name = "no_show_correction_reason", length = 255)
	private String noShowCorrectionReason;

	@Column(name = "no_show_corrected_at", columnDefinition = "datetime(6)")
	private LocalDateTime noShowCorrectedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "no_show_corrected_by_id")
	private User noShowCorrectedBy;

	public Reservation(User user, Resource resource, LocalDateTime startTime, LocalDateTime endTime,
			String purpose, ReservationStatus status) {
		this.user = user;
		this.resource = resource;
		this.startTime = startTime;
		this.endTime = endTime;
		this.purpose = purpose;
		this.status = status;
	}

	// 검증된 상태 전이와 반려 사유 기록.
	public void changeStatus(ReservationStatus status, String rejectReason) {
		this.status = status;
		this.rejectReason = rejectReason;
	}

	// 노쇼 상태 전환과 실제 처리 시각 기록.
	public void markNoShow(LocalDateTime now) {
		changeStatus(ReservationStatus.NO_SHOW, null);
		noShowAt = now;
	}

	// 사용 중 상태 전환과 사용 시작 시각 기록.
	public void startUse(LocalDateTime now) {
		changeStatus(ReservationStatus.IN_USE, null);
		useStartedAt = now;
	}

	// 정정된 예약의 노쇼 시각을 비우고 관리자 감사 정보 기록.
	public void correctNoShow(String reason, User correctedBy, LocalDateTime correctedAt) {
		changeStatus(ReservationStatus.RETURNED, null);
		noShowAt = null;
		noShowCorrectionReason = reason;
		noShowCorrectedBy = correctedBy;
		noShowCorrectedAt = correctedAt;
	}

	// 사용 시작은 예약 시작 시각부터 30분 경계 직전까지만 허용.
	public boolean canStartUse(LocalDateTime now) {
		return status == ReservationStatus.APPROVED && !now.isBefore(startTime)
				&& now.isBefore(startTime.plus(CHECK_IN_GRACE));
	}

	// 승인된 예약의 시작 후 30분 경과 여부 확인.
	public boolean isDueForNoShow(LocalDateTime now) {
		return status == ReservationStatus.APPROVED && !now.isBefore(startTime.plus(CHECK_IN_GRACE));
	}

	// 예약 시작 10분 전 정각까지 취소 허용.
	public boolean isBeforeCancellationDeadline(LocalDateTime now) {
		return !now.isAfter(startTime.minusMinutes(10));
	}
}
