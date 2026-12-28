/*
작성자: 최용건
작성일: 2026-12-04
설명: 사용자 정보, 권한, 저장소 및 개발용 시드 계정 관리
2026-12-07 수정: 인증용 이메일 기반 사용자 조회 추가
2026-12-09 수정: 노쇼 예약 제한의 동시 갱신을 위한 사용자 잠금 조회 추가
2026-12-10 수정: 사용자 잠금 조회의 용도 설명 추가
*/
package com.liontech.reservation.domain.user;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// 회원 가입 중복 확인 및 인증용 이메일 조회.
public interface UserRepository extends JpaRepository<User, Long> {
	boolean existsByEmail(String email);

	Optional<User> findByEmail(String email);

	// 예약 신청과 노쇼 패널티 변경 시 사용자 제한 상태 직렬화.
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select user from User user where user.id = :id")
	Optional<User> findForUpdate(@Param("id") Long id);
}
