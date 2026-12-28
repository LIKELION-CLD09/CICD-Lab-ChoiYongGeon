/*
작성자: 최용건
작성일: 2026-12-08
설명: API 입력 및 도메인 예외의 공통 HTTP 응답 변환
2026-12-10 수정: 공통 오류 변환과 예외 처리 기준 설명 추가
2026-12-21 추가: 객체 스토리지 예외(StorageException) 및 업로드 용량 초과 예외 응답 처리 추가
*/
package com.liontech.reservation.common.exception;

import com.liontech.reservation.auth.exception.DuplicateEmailException;
import com.liontech.reservation.reservation.exception.ReservationException;
import com.liontech.reservation.resource.exception.ResourceException;
import com.liontech.reservation.storage.exception.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	// 도메인 예외가 지정한 HTTP 상태와 오류 코드를 그대로 반환.
	@ExceptionHandler(ResourceException.class)
	public ResponseEntity<ApiErrorResponse> handleResource(ResourceException exception) {
		return error(exception.getStatus(), exception.getCode(), exception.getMessage());
	}

	@ExceptionHandler(ReservationException.class)
	public ResponseEntity<ApiErrorResponse> handleReservation(ReservationException exception) {
		return error(exception.getStatus(), exception.getCode(), exception.getMessage());
	}

	// 객체 스토리지 연동 및 검증 예외 응답 반환
	@ExceptionHandler(StorageException.class)
	public ResponseEntity<ApiErrorResponse> handleStorage(StorageException exception) {
		return error(exception.getStatus(), exception.getCode(), exception.getMessage());
	}

	// 멀티파트 업로드 파일 크기 상한 초과 시 413 응답 반환
	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException exception) {
		return error(HttpStatus.PAYLOAD_TOO_LARGE, "S004", "업로드 파일 크기가 허용 한도를 초과했습니다.");
	}

	@ExceptionHandler(DuplicateEmailException.class)
	public ResponseEntity<ApiErrorResponse> handleDuplicate(DuplicateEmailException exception) {
		return error(HttpStatus.CONFLICT, "U002", exception.getMessage());
	}

	@ExceptionHandler(BadCredentialsException.class)
	public ResponseEntity<ApiErrorResponse> handleCredentials(BadCredentialsException exception) {
		return error(HttpStatus.UNAUTHORIZED, "A003", "이메일 또는 비밀번호가 올바르지 않습니다.");
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException exception) {
		return error(HttpStatus.FORBIDDEN, "A004", "접근 권한이 없습니다.");
	}

	@ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
			MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
	public ResponseEntity<ApiErrorResponse> handleInvalidInput(Exception exception) {
		return error(HttpStatus.BAD_REQUEST, "C001", "잘못된 입력값입니다.");
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException exception) {
		return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
				.headers(headers -> headers.setAllow(exception.getSupportedHttpMethods()))
				.contentType(MediaType.APPLICATION_JSON)
				.body(ApiErrorResponse.of(HttpStatus.METHOD_NOT_ALLOWED, "C002", "지원하지 않는 HTTP 메서드입니다."));
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNotFound(NoResourceFoundException exception) {
		return error(HttpStatus.NOT_FOUND, "C004", "요청한 경로를 찾을 수 없습니다.");
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleUnsupportedMedia(HttpMediaTypeNotSupportedException exception) {
		return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
				.headers(headers -> headers.addAll(exception.getHeaders()))
				.contentType(MediaType.APPLICATION_JSON)
				.body(ApiErrorResponse.of(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "C005", "지원하지 않는 미디어 타입입니다."));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception exception) {
		// 처리하지 않은 프레임워크 4xx 응답의 상태와 헤더 보존.
		if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
			return ResponseEntity.status(errorResponse.getStatusCode())
					.headers(headers -> headers.addAll(errorResponse.getHeaders()))
					.contentType(MediaType.APPLICATION_JSON)
					.body(ApiErrorResponse.of(errorResponse.getStatusCode(), "C006", "요청을 처리할 수 없습니다."));
		}
		// 예상하지 못한 서버 오류는 상세 로그를 남기고 공통 메시지 반환.
		log.error("처리되지 않은 API 오류", exception);
		return error(HttpStatus.INTERNAL_SERVER_ERROR, "C003", "서버 내부 오류가 발생했습니다.");
	}

	private ResponseEntity<ApiErrorResponse> error(HttpStatus status, String code, String message) {
		return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
				.body(ApiErrorResponse.of(status, code, message));
	}
}
