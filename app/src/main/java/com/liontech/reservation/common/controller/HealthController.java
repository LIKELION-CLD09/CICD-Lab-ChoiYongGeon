/*
작성자: 최용건
작성일: 2026-12-14
설명: 무중단 배포 및 헬스체크용 상태·버전·슬롯 식별 컨트롤러
2026-12-15 추가: 장애 버전 시뮬레이션을 위한 app.health.healthy 속성 및 503 응답 분기 추가
2026-12-31 추가: End-to-End CI/CD 자동 배포 시연용 message 응답 필드 추가
*/
package com.liontech.reservation.common.controller;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

	// 애플리케이션 버전, 배포 슬롯 및 헬스 상태 시뮬레이션 값 보관
	private final String appVersion;
	private final String appSlot;
	private final boolean appHealthy;

	// 환경 변수 기반 버전, 슬롯 및 헬스 상태 속성 주입
	public HealthController(
			@Value("${app.version:v1}") String appVersion,
			@Value("${app.slot:local}") String appSlot,
			@Value("${app.health.healthy:true}") boolean appHealthy) {
		this.appVersion = appVersion;
		this.appSlot = appSlot;
		this.appHealthy = appHealthy;
	}

	// 로드밸런서 및 Nginx 헬스체크와 현재 활성 버전·슬롯 식별 응답 반환
	@GetMapping("/health")
	public ResponseEntity<Map<String, String>> health() {
		// 현재 컨테이너 또는 호스트 이름 조회
		String hostname = resolveHostname();
		// 설정된 헬스 상태에 따른 상태 코드 및 상태 문자열 결정
		HttpStatus status = appHealthy ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
		String state = appHealthy ? "UP" : "DOWN";
		// 헬스체크 상태, 버전, 슬롯, 호스트명, 자동 배포 시연 메시지를 담은 JSON 바디 구성
		Map<String, String> body = Map.of(
				"status", state,
				"version", appVersion,
				"slot", appSlot,
				"hostname", hostname,
				"message", "Auto Deployed via GitHub Actions + GHCR + Argo CD!");
		// 버전 및 슬롯 식별 헤더를 포함한 상태 응답 반환(정상 200 / 장애 시뮬레이션 503)
		return ResponseEntity.status(status)
				.header("X-App-Version", appVersion)
				.header("X-App-Slot", appSlot)
				.body(body);
	}

	// 로컬 호스트명 조회 및 실패 시 기본값 반환
	private String resolveHostname() {
		try {
			return InetAddress.getLocalHost().getHostName();
		} catch (UnknownHostException ignored) {
			return "unknown";
		}
	}
}
