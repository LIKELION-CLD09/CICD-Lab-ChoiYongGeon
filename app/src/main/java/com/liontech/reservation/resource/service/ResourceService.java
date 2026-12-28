/*
작성자: 최용건
작성일: 2026-12-07
설명: 공유 자원의 검색, 등록, 변경 및 비활성화 규칙 처리
2026-12-08 수정: 자원 상태 변경 시 예약 신청과 직렬화되도록 잠금 적용
2026-12-08 수정: 예약 가능 후보 슬롯 조회 기능 추가
2026-12-09 수정: 사용 중인 예약을 활성 예약으로 취급
2026-12-10 수정: 예약 가능 후보 및 자원 상태 변경 규칙 설명 추가
*/
package com.liontech.reservation.resource.service;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.liontech.reservation.domain.reservation.Reservation;
import com.liontech.reservation.domain.reservation.ReservationRepository;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import com.liontech.reservation.domain.resource.Resource;
import com.liontech.reservation.domain.resource.ResourceRepository;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.resource.ResourceType;
import com.liontech.reservation.resource.dto.ResourceAvailabilityResponse;
import com.liontech.reservation.resource.dto.ResourceRequest;
import com.liontech.reservation.resource.dto.ResourceResponse;
import com.liontech.reservation.resource.exception.ResourceException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResourceService {

	private static final ZoneId KOREA_TIME_ZONE = ZoneId.of("Asia/Seoul");
	private static final int MIN_RESERVATION_MINUTES = 30;
	private static final int MAX_RESERVATION_MINUTES = 8 * 60;
	private static final int MAX_AVAILABILITY_DAYS = 7;
	private final ResourceRepository resourceRepository;
	private final ReservationRepository reservationRepository;

	public ResourceService(ResourceRepository resourceRepository, ReservationRepository reservationRepository) {
		this.resourceRepository = resourceRepository;
		this.reservationRepository = reservationRepository;
	}

	// 활성 자원에 대한 선택적 검색 조건 및 페이지 적용.
	@Transactional(readOnly = true)
	public Page<ResourceResponse> search(ResourceType type, ResourceStatus status, Integer minCapacity,
			String keyword, int page, int size) {
		if (page < 0 || size < 1 || (minCapacity != null && minCapacity < 0)) {
			throw new ResourceException(HttpStatus.BAD_REQUEST, "C001", "잘못된 검색 조건입니다.");
		}
		Specification<Resource> specification = (root, query, cb) -> {
			var predicate = cb.isFalse(root.get("deleted"));
			if (type != null) {
				predicate = cb.and(predicate, cb.equal(root.get("type"), type));
			}
			if (status != null) {
				predicate = cb.and(predicate, cb.equal(root.get("status"), status));
			}
			if (minCapacity != null) {
				predicate = cb.and(predicate, cb.ge(root.get("capacity"), minCapacity));
			}
			// 검색어의 LIKE 와일드카드 이스케이프 및 이름·위치 검색.
			if (keyword != null && !keyword.isBlank()) {
				String search = "%" + keyword.toLowerCase(Locale.ROOT)
						.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
				predicate = cb.and(predicate, cb.or(
						cb.like(cb.lower(root.get("name")), search, '\\'),
						cb.like(cb.lower(root.get("location")), search, '\\')));
			}
			return predicate;
		};
		return resourceRepository.findAll(specification, PageRequest.of(page, size, Sort.by("id")))
				.map(ResourceResponse::from);
	}

	// 활성 자원의 상세 정보 조회.
	@Transactional(readOnly = true)
	public ResourceResponse get(Long id) {
		return ResourceResponse.from(findActive(id));
	}

	// 지정 기간 내 미래의 예약 가능 후보 시각 조회.
	@Transactional(readOnly = true)
	public ResourceAvailabilityResponse availability(Long id, LocalDateTime from, LocalDateTime to,
			int durationMinutes, int stepMinutes) {
		if (from == null || to == null || !from.isBefore(to)
				|| Duration.between(from, to).compareTo(Duration.ofDays(MAX_AVAILABILITY_DAYS)) > 0
				|| from.getNano() % 1000 != 0 || to.getNano() % 1000 != 0
				|| durationMinutes < MIN_RESERVATION_MINUTES || durationMinutes > MAX_RESERVATION_MINUTES
				|| stepMinutes < 1 || stepMinutes > MAX_RESERVATION_MINUTES) {
			throw new ResourceException(HttpStatus.BAD_REQUEST, "C001", "잘못된 예약 가능 시간 조회 조건입니다.");
		}

		Resource resource = findActive(id);
		List<LocalDateTime> slots = new ArrayList<>();
		// 사용 가능 자원만 후보를 계산하고 다른 상태는 빈 목록 반환.
		if (resource.getStatus() == ResourceStatus.AVAILABLE) {
			Duration duration = Duration.ofMinutes(durationMinutes);
			Duration step = Duration.ofMinutes(stepMinutes);
			LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE);
			List<Reservation> overlappingReservations =
					reservationRepository.findByResourceIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
							id, List.of(ReservationStatus.PENDING, ReservationStatus.APPROVED, ReservationStatus.IN_USE), to, from);

			// 검색 시작부터 간격별 후보를 생성해 과거 및 활성 예약 겹침 제외.
			for (LocalDateTime candidate = from; !candidate.isAfter(to);) {
				Duration remaining = Duration.between(candidate, to);
				if (remaining.compareTo(duration) < 0) {
					break;
				}
				LocalDateTime candidateEnd = candidate.plus(duration);
				LocalDateTime candidateStart = candidate;
				if (!candidateStart.isBefore(now) && overlappingReservations.stream().noneMatch(reservation ->
						reservation.getStartTime().isBefore(candidateEnd)
								&& reservation.getEndTime().isAfter(candidateStart))) {
					slots.add(candidateStart);
				}
				if (remaining.compareTo(step) < 0) {
					break;
				}
				candidate = candidate.plus(step);
			}
		}
		return new ResourceAvailabilityResponse(id, durationMinutes, stepMinutes, slots);
	}

	// 시리얼 번호 중복 확인 및 사용 가능 상태로 신규 등록.
	@Transactional
	public ResourceResponse create(ResourceRequest.Create request) {
		checkSerialNumber(request.serialNumber(), null);
		Resource resource = Resource.builder()
				.name(request.name()).type(request.type()).status(ResourceStatus.AVAILABLE)
				.location(request.location()).description(request.description()).capacity(request.capacity())
				.amenities(request.amenities()).category(request.category()).modelName(request.modelName())
				.serialNumber(request.serialNumber()).build();
		return ResourceResponse.from(save(resource));
	}

	// 기존 자원의 정보 교체 및 시리얼 번호 중복 확인.
	@Transactional
	public ResourceResponse update(Long id, ResourceRequest.Update request) {
		Resource resource = findActive(id);
		checkSerialNumber(request.serialNumber(), id);
		resource.update(request.name(), request.location(), request.description(), request.capacity(),
				request.amenities(), request.category(), request.modelName(), request.serialNumber());
		return ResourceResponse.from(save(resource));
	}

	// 미종료 유효 예약 존재 시 점검·사용 불가 상태 전환 차단.
	@Transactional
	public ResourceResponse changeStatus(Long id, ResourceStatus status) {
		Resource resource = resourceRepository.findActiveForUpdate(id)
				.orElseThrow(() -> new ResourceException(HttpStatus.NOT_FOUND, "S001",
						"존재하지 않거나 비활성화된 자원입니다."));
		// 미종료 활성 예약이 있으면 점검·사용 불가 상태로의 변경 차단.
		if (status != ResourceStatus.AVAILABLE && status != resource.getStatus()
				&& reservationRepository.existsByResourceIdAndStatusInAndEndTimeAfter(id,
						List.of(ReservationStatus.PENDING, ReservationStatus.APPROVED, ReservationStatus.IN_USE),
						LocalDateTime.now(KOREA_TIME_ZONE))) {
			throw new ResourceException(HttpStatus.CONFLICT, "S003", "유효한 예약이 존재하여 자원 상태를 변경할 수 없습니다.");
		}
		resource.changeStatus(status);
		return ResourceResponse.from(resource);
	}

	// 한국 시간 기준 삭제 시각 기록 및 자원 비활성화.
	@Transactional
	public void deactivate(Long id) {
		findActive(id).deactivate(LocalDateTime.now(KOREA_TIME_ZONE));
	}

	// 존재하지 않거나 비활성화된 자원에 대한 404 처리.
	private Resource findActive(Long id) {
		return resourceRepository.findByIdAndDeletedFalse(id)
				.orElseThrow(() -> new ResourceException(HttpStatus.NOT_FOUND, "S001",
						"존재하지 않거나 비활성화된 자원입니다."));
	}

	// 현재 자원을 제외한 관리 번호 중복 검사.
	private void checkSerialNumber(String serialNumber, Long id) {
		if (serialNumber != null && (id == null ? resourceRepository.existsBySerialNumber(serialNumber)
				: resourceRepository.existsBySerialNumberAndIdNot(serialNumber, id))) {
			throw new ResourceException(HttpStatus.CONFLICT, "S002", "이미 등록된 관리 번호입니다.");
		}
	}

	// 동시 요청으로 발생한 시리얼 번호 고유 제약 충돌의 409 변환.
	private Resource save(Resource resource) {
		try {
			return resourceRepository.saveAndFlush(resource);
		} catch (DataIntegrityViolationException exception) {
			// 사전 중복 검사 이후 데이터베이스 고유 제약 충돌 확인.
			for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
				if (resource.getSerialNumber() != null && cause instanceof SQLException sqlException
						&& ("23505".equals(sqlException.getSQLState()) || sqlException.getErrorCode() == 1062)) {
					throw new ResourceException(HttpStatus.CONFLICT, "S002", "이미 등록된 관리 번호입니다.");
				}
			}
			throw exception;
		}
	}
}
