/*
작성자: 최용건
작성일: 2026-12-08
설명: 예약 가능 여부 검증 및 예약 신청 규칙 처리
2026-12-08 수정: 저장 정밀도를 초과하는 예약 시각 입력 차단
2026-12-08 수정: 예약 소유권, 조회, 취소 및 관리자 상태 전이 처리
2026-12-08 수정: 본인 및 관리자 예약의 자원별 조건 검색 추가
2026-12-08 수정: 예약 신청 최소·최대 이용 시간 제한 추가
2026-12-09 수정: 노쇼 3회 누적 시 7일 예약 제한 적용
2026-12-09 수정: 사용자 사용 시작·완료 및 자동 노쇼와 관리자 정정 처리
2026-12-09 수정: 관리자 노쇼 정정 사유와 감사 정보 저장
2026-12-10 수정: 예약 검증, 상태 전이 및 패널티 처리 주석 보완
*/
package com.liontech.reservation.reservation.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.liontech.reservation.auth.security.CustomUserDetails;
import com.liontech.reservation.domain.reservation.Reservation;
import com.liontech.reservation.domain.reservation.ReservationRepository;
import com.liontech.reservation.domain.reservation.ReservationStatus;
import com.liontech.reservation.domain.resource.Resource;
import com.liontech.reservation.domain.resource.ResourceRepository;
import com.liontech.reservation.domain.resource.ResourceStatus;
import com.liontech.reservation.domain.user.User;
import com.liontech.reservation.domain.user.UserRepository;
import com.liontech.reservation.reservation.dto.ReservationRequest;
import com.liontech.reservation.reservation.dto.ReservationResponse;
import com.liontech.reservation.reservation.dto.ReservationDetailResponse;
import com.liontech.reservation.reservation.exception.ReservationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

	private static final ZoneId KOREA_TIME_ZONE = ZoneId.of("Asia/Seoul");
	private static final Duration MIN_RESERVATION_DURATION = Duration.ofMinutes(30);
	private static final Duration MAX_RESERVATION_DURATION = Duration.ofHours(8);
	private static final int NO_SHOW_PENALTY_INTERVAL = 3;
	private static final Duration NO_SHOW_PENALTY_DURATION = Duration.ofDays(7);
	private static final List<ReservationStatus> ACTIVE_STATUSES =
			List.of(ReservationStatus.PENDING, ReservationStatus.APPROVED, ReservationStatus.IN_USE);

	private final ReservationRepository reservationRepository;
	private final ResourceRepository resourceRepository;
	private final UserRepository userRepository;

	public ReservationService(ReservationRepository reservationRepository, ResourceRepository resourceRepository,
			UserRepository userRepository) {
		this.reservationRepository = reservationRepository;
		this.resourceRepository = resourceRepository;
		this.userRepository = userRepository;
	}

	// 자원 잠금 안에서 시간·상태·중복을 검사하고 PENDING 예약 생성.
	@Transactional
	public ReservationResponse create(CustomUserDetails userDetails, ReservationRequest request) {
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE);
		if (request.startTime().isBefore(now) || !request.startTime().isBefore(request.endTime())) {
			throw new ReservationException(HttpStatus.BAD_REQUEST, "R002",
					"예약 시간은 현재 이후이며 시작 시각이 종료 시각보다 빨라야 합니다.");
		}
		Duration duration = Duration.between(request.startTime(), request.endTime());
		if (duration.compareTo(MIN_RESERVATION_DURATION) < 0
				|| duration.compareTo(MAX_RESERVATION_DURATION) > 0) {
			throw new ReservationException(HttpStatus.BAD_REQUEST, "R002",
					"예약 시간은 최소 30분, 최대 8시간이어야 합니다.");
		}
		// 데이터베이스 저장 정밀도인 마이크로초보다 작은 단위 차단.
		if (request.startTime().getNano() % 1000 != 0 || request.endTime().getNano() % 1000 != 0) {
			throw new ReservationException(HttpStatus.BAD_REQUEST, "R002",
					"예약 시각은 소수점 이하 6자리까지만 입력할 수 있습니다.");
		}

		// 사용자 잠금으로 노쇼 패널티 변경과 예약 신청의 제한 검사 직렬화.
		User user = userRepository.findForUpdate(userDetails.getUser().getId()).orElseThrow(this::userNotFound);
		if (user.isReservationBlocked(LocalDateTime.now(KOREA_TIME_ZONE))) {
			throw new ReservationException(HttpStatus.CONFLICT, "R008",
					"노쇼 누적 패널티로 예약이 제한되어 있습니다. 제한 종료 시각: " + user.getReservationBlockedUntil());
		}

		// 자원 잠금을 유지한 채 활성 예약의 시간 겹침을 검사하고 저장.
		Resource resource = resourceRepository.findActiveForUpdate(request.resourceId())
				.orElseThrow(() -> new ReservationException(HttpStatus.NOT_FOUND, "R001",
						"존재하지 않거나 비활성화된 자원입니다."));
		if (resource.getStatus() != ResourceStatus.AVAILABLE) {
			throw new ReservationException(HttpStatus.CONFLICT, "R003", "현재 예약할 수 없는 자원입니다.");
		}
		if (reservationRepository.existsByResourceIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
				resource.getId(), ACTIVE_STATUSES, request.endTime(), request.startTime())) {
			throw new ReservationException(HttpStatus.CONFLICT, "R004", "이미 해당 시간에 예약이 있습니다.");
		}

		Reservation reservation = new Reservation(userRepository.getReferenceById(userDetails.getUser().getId()),
				resource, request.startTime(), request.endTime(), request.purpose(), ReservationStatus.PENDING);
		return ReservationResponse.from(reservationRepository.save(reservation));
	}

	// 시작 날짜 기준 필터와 사용자 소유 조건을 적용한 목록 조회.
	@Transactional(readOnly = true)
	public Page<ReservationDetailResponse> listMine(CustomUserDetails userDetails, ReservationStatus status,
			Long resourceId, LocalDate fromDate, LocalDate toDate, int page, int size) {
		return search(userDetails.getUser().getId(), status, resourceId, fromDate, toDate, page, size);
	}

	@Transactional(readOnly = true)
	public Page<ReservationDetailResponse> listAll(ReservationStatus status, Long resourceId,
			LocalDate fromDate, LocalDate toDate, int page, int size) {
		return search(null, status, resourceId, fromDate, toDate, page, size);
	}

	private Page<ReservationDetailResponse> search(Long userId, ReservationStatus status, Long resourceId,
			LocalDate fromDate, LocalDate toDate, int page, int size) {
		if (page < 0 || size < 1 || (resourceId != null && resourceId < 1)
				|| (fromDate != null && toDate != null && fromDate.isAfter(toDate))
				|| LocalDate.MAX.equals(toDate)) {
			throw new ReservationException(HttpStatus.BAD_REQUEST, "C001", "잘못된 검색 조건입니다.");
		}
		Specification<Reservation> specification = (root, query, cb) -> {
			var predicate = cb.conjunction();
			if (userId != null) {
				predicate = cb.and(predicate, cb.equal(root.get("user").get("id"), userId));
			}
			if (status != null) {
				predicate = cb.and(predicate, cb.equal(root.get("status"), status));
			}
			if (resourceId != null) {
				predicate = cb.and(predicate, cb.equal(root.get("resource").get("id"), resourceId));
			}
			if (fromDate != null) {
				predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("startTime"), fromDate.atStartOfDay()));
			}
			// 종료 날짜 전체를 포함하도록 다음 날 자정 이전으로 비교.
			if (toDate != null) {
				predicate = cb.and(predicate, cb.lessThan(root.get("startTime"), toDate.plusDays(1).atStartOfDay()));
			}
			return predicate;
		};
		return reservationRepository.findAll(specification, PageRequest.of(page, size, Sort.by("id")))
				.map(ReservationDetailResponse::from);
	}

	@Transactional(readOnly = true)
	public ReservationDetailResponse getMine(Long id, CustomUserDetails userDetails) {
		Reservation reservation = reservationRepository.findById(id).orElseThrow(this::notFound);
		checkOwner(reservation, userDetails);
		return ReservationDetailResponse.from(reservation);
	}

	// 소유자와 취소 마감 시각 확인 후 취소 처리.
	@Transactional
	public ReservationDetailResponse cancel(Long id, CustomUserDetails userDetails) {
		Reservation reservation = reservationRepository.findForUpdate(id).orElseThrow(this::notFound);
		checkOwner(reservation, userDetails);
		if (reservation.getStatus() != ReservationStatus.PENDING
				&& reservation.getStatus() != ReservationStatus.APPROVED) {
			throw invalidTransition();
		}
		if (!reservation.isBeforeCancellationDeadline(LocalDateTime.now(KOREA_TIME_ZONE))) {
			throw new ReservationException(HttpStatus.CONFLICT, "R007", "이용 시작 10분 전 이후에는 취소할 수 없습니다.");
		}
		reservation.changeStatus(ReservationStatus.CANCELED, null);
		return ReservationDetailResponse.from(reservation);
	}

	// 시작 시각부터 30분 경계 직전까지만 본인 예약의 사용 시작 허용.
	@Transactional
	public ReservationDetailResponse startUse(Long id, CustomUserDetails userDetails) {
		Reservation reservation = reservationRepository.findForUpdate(id).orElseThrow(this::notFound);
		checkOwner(reservation, userDetails);
		LocalDateTime now = LocalDateTime.now(KOREA_TIME_ZONE);
		if (reservation.getStatus() != ReservationStatus.APPROVED) {
			throw invalidTransition();
		}
		if (!reservation.canStartUse(now)) {
			throw new ReservationException(HttpStatus.CONFLICT, "R010",
					"예약 사용 시작은 시작 시각부터 30분 경계 직전까지 가능합니다.");
		}
		reservation.startUse(now);
		return ReservationDetailResponse.from(reservation);
	}

	// 사용 중인 본인 예약을 반납 완료 상태로 전환.
	@Transactional
	public ReservationDetailResponse finishUse(Long id, CustomUserDetails userDetails) {
		Reservation reservation = reservationRepository.findForUpdate(id).orElseThrow(this::notFound);
		checkOwner(reservation, userDetails);
		if (reservation.getStatus() != ReservationStatus.IN_USE) {
			throw invalidTransition();
		}
		reservation.changeStatus(ReservationStatus.RETURNED, null);
		return ReservationDetailResponse.from(reservation);
	}

	// 자동 처리 시 잠금 획득 후 현재 상태와 마감 시각 재검증.
	@Transactional
	public void markNoShowIfDue(Long id, LocalDateTime now) {
		Reservation reservation = reservationRepository.findForUpdate(id).orElseThrow(this::notFound);
		if (reservation.isDueForNoShow(now)) {
			applyNoShow(reservation, now);
		}
	}

	// 노쇼 정정 내역을 저장하고 남은 노쇼 이력으로 제한 시각 재계산.
	@Transactional
	public ReservationDetailResponse correctNoShow(Long id, String correctionReason, User correctedBy) {
		Reservation reservation = reservationRepository.findForUpdate(id).orElseThrow(this::notFound);
		if (reservation.getStatus() != ReservationStatus.NO_SHOW) {
			throw invalidTransition();
		}
		User user = userRepository.findForUpdate(reservation.getUser().getId()).orElseThrow(this::userNotFound);
		reservation.correctNoShow(correctionReason, correctedBy, LocalDateTime.now(KOREA_TIME_ZONE));
		// 변경된 예약 상태를 노쇼 이력 조회에 먼저 반영.
		reservationRepository.flush();
		List<LocalDateTime> times = reservationRepository.findNoShowTimes(user.getId(), ReservationStatus.NO_SHOW);
		int penaltyCount = times.size() / NO_SHOW_PENALTY_INTERVAL;
		user.applyNoShowPenalty(penaltyCount == 0 ? null
				: times.get(penaltyCount * NO_SHOW_PENALTY_INTERVAL - 1).plus(NO_SHOW_PENALTY_DURATION));
		return ReservationDetailResponse.from(reservation);
	}

	// 관리자 전이는 하나의 예약 행을 잠근 후 현재 상태에 따라 검증.
	@Transactional
	public ReservationDetailResponse transition(Long id, ReservationStatus target, String rejectReason) {
		Reservation reservation = reservationRepository.findForUpdate(id).orElseThrow(this::notFound);
		ReservationStatus current = reservation.getStatus();
		boolean allowed = (current == ReservationStatus.PENDING
				&& (target == ReservationStatus.APPROVED || target == ReservationStatus.REJECTED))
				|| (current == ReservationStatus.APPROVED
				&& (target == ReservationStatus.RETURNED || target == ReservationStatus.NO_SHOW));
		if (!allowed) {
			throw invalidTransition();
		}
		if (target == ReservationStatus.REJECTED
				&& (rejectReason == null || rejectReason.isBlank() || rejectReason.length() > 255)) {
			throw new ReservationException(HttpStatus.BAD_REQUEST, "C001", "반려 사유를 입력해야 합니다.");
		}
		if (target == ReservationStatus.NO_SHOW) {
			applyNoShow(reservation, LocalDateTime.now(KOREA_TIME_ZONE));
		} else {
			reservation.changeStatus(target, target == ReservationStatus.REJECTED ? rejectReason : null);
		}
		return ReservationDetailResponse.from(reservation);
	}

	// 누적 노쇼가 세 건의 배수에 도달할 때마다 7일 예약 제한 적용.
	private void applyNoShow(Reservation reservation, LocalDateTime now) {
		User user = userRepository.findForUpdate(reservation.getUser().getId()).orElseThrow(this::userNotFound);
		reservation.markNoShow(now);
		reservationRepository.flush();
		long noShowCount = reservationRepository.countByUser_IdAndStatus(user.getId(), ReservationStatus.NO_SHOW);
		if (noShowCount % NO_SHOW_PENALTY_INTERVAL == 0) {
			user.applyNoShowPenalty(now.plus(NO_SHOW_PENALTY_DURATION));
		}
	}

	private void checkOwner(Reservation reservation, CustomUserDetails userDetails) {
		if (!reservation.getUser().getId().equals(userDetails.getUser().getId())) {
			throw new ReservationException(HttpStatus.FORBIDDEN, "A004", "접근 권한이 없습니다.");
		}
	}

	private ReservationException notFound() {
		return new ReservationException(HttpStatus.NOT_FOUND, "R001", "존재하지 않는 예약입니다.");
	}

	private ReservationException userNotFound() {
		return new ReservationException(HttpStatus.NOT_FOUND, "R009", "예약 신청자를 찾을 수 없습니다.");
	}

	private ReservationException invalidTransition() {
		return new ReservationException(HttpStatus.CONFLICT, "R006", "허용되지 않는 예약 상태 변경 요청입니다.");
	}
}
