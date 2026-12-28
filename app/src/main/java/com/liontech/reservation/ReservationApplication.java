/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 관리 애플리케이션 실행 진입점
2026-12-07 수정: 실행 진입점 설명 보완
2026-12-09 수정: 예약 노쇼 및 시작 알림 스케줄링 활성화
*/
package com.liontech.reservation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ReservationApplication {

	// Spring Boot 애플리케이션 실행.
	public static void main(String[] args) {
		SpringApplication.run(ReservationApplication.class, args);
	}

}
