/*
작성자: 최용건
작성일: 2026-12-04
설명: 예약 가능한 공유 자원 정보, 유형 및 상태 정의
2026-12-07 수정: 자원 시드 데이터 설명 정리
*/
package com.liontech.reservation.domain.resource;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DevelopmentResourceSeeder implements ApplicationRunner {

	private final ResourceRepository resourceRepository;

	public DevelopmentResourceSeeder(ResourceRepository resourceRepository) {
		this.resourceRepository = resourceRepository;
	}

	// 기존 자원을 보존하면서 개발용 회의실과 장비 생성.
	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		List<Resource> resources = List.of(
				Resource.builder().name("회의실 A").type(ResourceType.ROOM).status(ResourceStatus.AVAILABLE)
						.location("2층").capacity(6).build(),
				Resource.builder().name("회의실 B").type(ResourceType.ROOM).status(ResourceStatus.AVAILABLE)
						.location("3층").capacity(10).build(),
				Resource.builder().name("회의실 C").type(ResourceType.ROOM).status(ResourceStatus.AVAILABLE)
						.location("4층").capacity(20).build(),
				Resource.builder().name("노트북 01").type(ResourceType.EQUIPMENT).status(ResourceStatus.AVAILABLE)
						.location("총무팀").category("노트북").serialNumber("SEED-LAPTOP-01").build(),
				Resource.builder().name("노트북 02").type(ResourceType.EQUIPMENT).status(ResourceStatus.AVAILABLE)
						.location("총무팀").category("노트북").serialNumber("SEED-LAPTOP-02").build(),
				Resource.builder().name("프로젝터 01").type(ResourceType.EQUIPMENT).status(ResourceStatus.AVAILABLE)
						.location("총무팀").category("프로젝터").serialNumber("SEED-PROJECTOR-01").build());
		for (Resource resource : resources) {
			// 장비는 시리얼 번호, 시리얼 번호가 없는 자원은 이름과 유형으로 중복 확인.
			boolean exists = resource.getSerialNumber() == null
					? resourceRepository.existsByNameAndType(resource.getName(), resource.getType())
					: resourceRepository.existsBySerialNumber(resource.getSerialNumber());
			if (!exists) {
				resourceRepository.save(resource);
			}
		}
	}
}
