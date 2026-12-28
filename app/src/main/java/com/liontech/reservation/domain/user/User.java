/*
작성자: 최용건
작성일: 2026-12-04
설명: 사용자 정보, 권한, 저장소 및 개발용 시드 계정 관리
2026-12-07 수정: 사용자 권한 저장 설명 정리
2026-12-09 수정: 노쇼 누적 패널티에 따른 예약 제한 상태 추가
2026-12-10 수정: 예약 제한 시각의 경계 조건 설명 추가
*/
package com.liontech.reservation.domain.user;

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 100)
	private String email;

	@Column(nullable = false, length = 255)
	private String password;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(nullable = false, length = 50)
	private String department;

	// enum 순서가 아닌 권한 이름의 문자열 저장.
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 20)
	private Role role;

	@Column(name = "reservation_blocked_until", columnDefinition = "datetime")
	private LocalDateTime reservationBlockedUntil;

	public User(String email, String password, String name, String department, Role role) {
		this.email = email;
		this.password = password;
		this.name = name;
		this.department = department;
		this.role = role;
	}

	// 제한 종료 시각 전까지만 예약 신청 차단.
	public boolean isReservationBlocked(LocalDateTime now) {
		return reservationBlockedUntil != null && now.isBefore(reservationBlockedUntil);
	}

	// 정정으로 제한이 해제되는 경우 null 저장 가능.
	public void applyNoShowPenalty(LocalDateTime blockedUntil) {
		this.reservationBlockedUntil = blockedUntil;
	}
}
