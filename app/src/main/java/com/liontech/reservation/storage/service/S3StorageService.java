/*
작성자: 최용건
작성일: 2026-12-21
설명: MinIO(S3 호환) 파일 업로드·목록·다운로드·Presigned URL·삭제 비즈니스 로직
2026-12-21 수정: 업로드 스트림 자동 종료, 목록 페이지네이션 및 파일명 정제 규칙 보완
*/
package com.liontech.reservation.storage.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.liontech.reservation.storage.dto.FileItemResponse;
import com.liontech.reservation.storage.dto.FileUploadResponse;
import com.liontech.reservation.storage.dto.PresignedUrlResponse;
import com.liontech.reservation.storage.exception.StorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

// S3Client 및 S3Presigner 기반 객체 스토리지 연동 서비스
@Service
public class S3StorageService {

	private static final long MIN_PRESIGN_SECONDS = 1L;
	private static final long MAX_PRESIGN_SECONDS = 3600L;

	private final S3Client s3Client;
	private final S3Presigner s3Presigner;
	private final String bucket;
	private final long defaultPresignExpirationSeconds;

	// S3 클라이언트, 대상 버킷 및 기본 Presigned URL 만료 시간 주입 생성자
	public S3StorageService(
			S3Client s3Client,
			S3Presigner s3Presigner,
			@Value("${storage.s3.bucket}") String bucket,
			@Value("${storage.s3.presign-expiration-seconds:300}") long defaultPresignExpirationSeconds
	) {
		this.s3Client = s3Client;
		this.s3Presigner = s3Presigner;
		this.bucket = bucket;
		this.defaultPresignExpirationSeconds = clampExpiration(defaultPresignExpirationSeconds);
	}

	// 멀티파트 파일 검증·파일명 정제 후 UUID 접두사 키로 버킷 업로드 수행
	public FileUploadResponse upload(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new StorageException(HttpStatus.BAD_REQUEST, "S001", "업로드할 파일이 비어 있습니다.");
		}
		String safeName = sanitizeFilename(file.getOriginalFilename());
		String key = UUID.randomUUID() + "-" + safeName;
		String contentType = (file.getContentType() != null && !file.getContentType().isBlank())
				? file.getContentType()
				: MediaType.APPLICATION_OCTET_STREAM_VALUE;

		PutObjectRequest request = PutObjectRequest.builder()
				.bucket(bucket)
				.key(key)
				.contentType(contentType)
				.build();
		// try-with-resources로 멀티파트 업로드 스트림 자동 종료 보장
		try (InputStream inputStream = file.getInputStream()) {
			s3Client.putObject(request, RequestBody.fromInputStream(inputStream, file.getSize()));
		} catch (IOException exception) {
			throw new StorageException(HttpStatus.INTERNAL_SERVER_ERROR, "S003", "파일 스트림을 읽지 못했습니다.", exception);
		}
		return new FileUploadResponse(bucket, key, contentType, file.getSize());
	}

	// 버킷 내 저장된 전체 객체 메타데이터 목록 페이지네이션 조회
	public List<FileItemResponse> list() {
		ListObjectsV2Request request = ListObjectsV2Request.builder()
				.bucket(bucket)
				.build();
		return s3Client.listObjectsV2Paginator(request).contents().stream()
				.map(obj -> new FileItemResponse(obj.key(), obj.size(), obj.lastModified()))
				.toList();
	}

	// 객체 키 검증 후 바이트 배열 및 콘텐츠 타입 다운로드 수행
	public DownloadedFile download(String key) {
		validateKey(key);
		GetObjectRequest request = GetObjectRequest.builder()
				.bucket(bucket)
				.key(key)
				.build();
		try {
			ResponseBytes<GetObjectResponse> object = s3Client.getObjectAsBytes(request);
			String contentType = (object.response().contentType() != null && !object.response().contentType().isBlank())
					? object.response().contentType()
					: MediaType.APPLICATION_OCTET_STREAM_VALUE;
			return new DownloadedFile(key, contentType, object.asByteArray());
		} catch (NoSuchKeyException exception) {
			throw new StorageException(HttpStatus.NOT_FOUND, "S002", "요청한 파일을 찾을 수 없습니다.", exception);
		}
	}

	// 객체 존재 확인 후 지정 만료 시간(1~3600초)의 다운로드 Presigned URL 발급
	public PresignedUrlResponse createPresignedDownloadUrl(String key, Long expirationSeconds) {
		validateKey(key);
		assertObjectExists(key);
		long ttlSeconds = expirationSeconds != null ? clampExpiration(expirationSeconds) : defaultPresignExpirationSeconds;

		GetObjectRequest getObjectRequest = GetObjectRequest.builder()
				.bucket(bucket)
				.key(key)
				.build();
		GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
				.signatureDuration(Duration.ofSeconds(ttlSeconds))
				.getObjectRequest(getObjectRequest)
				.build();
		PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
		return new PresignedUrlResponse(bucket, key, presigned.url().toString(), ttlSeconds);
	}

	// 객체 존재 확인 후 버킷에서 파일 삭제 수행
	public void delete(String key) {
		validateKey(key);
		assertObjectExists(key);
		DeleteObjectRequest request = DeleteObjectRequest.builder()
				.bucket(bucket)
				.key(key)
				.build();
		s3Client.deleteObject(request);
	}

	// 객체 존재 여부를 headObject로 확인해 부재 시 404 예외 발생
	private void assertObjectExists(String key) {
		try {
			s3Client.headObject(HeadObjectRequest.builder()
					.bucket(bucket)
					.key(key)
					.build());
		} catch (NoSuchKeyException exception) {
			throw new StorageException(HttpStatus.NOT_FOUND, "S002", "요청한 파일을 찾을 수 없습니다.", exception);
		}
	}

	// 경로 탐색 문자·슬래시·제어 문자(0~31, 127)를 차단하는 객체 키 검증
	private void validateKey(String key) {
		if (key == null || key.isBlank()
				|| key.contains("..")
				|| key.contains("/")
				|| key.contains("\\")
				|| key.chars().anyMatch(ch -> ch < 32 || ch == 127)) {
			throw new StorageException(HttpStatus.BAD_REQUEST, "S001", "유효하지 않은 파일 키입니다.");
		}
	}

	// 원본 파일명에서 경로 구분자·제어 문자·연속 점(..)을 제거해 validateKey 호환 보장
	private String sanitizeFilename(String originalFilename) {
		if (originalFilename == null || originalFilename.isBlank()) {
			return "file";
		}
		int lastSlash = Math.max(originalFilename.lastIndexOf('/'), originalFilename.lastIndexOf('\\'));
		String baseName = lastSlash >= 0 ? originalFilename.substring(lastSlash + 1) : originalFilename;
		String cleaned = baseName
				.replaceAll("[\\x00-\\x1F\\x7F\"/\\\\]", "_")
				.replaceAll("\\.{2,}", "_")
				.trim();
		return (cleaned.isEmpty() || ".".equals(cleaned)) ? "file" : cleaned;
	}

	// Presigned URL 만료 시간을 1~3600초 범위로 제한
	private long clampExpiration(long seconds) {
		return Math.max(MIN_PRESIGN_SECONDS, Math.min(MAX_PRESIGN_SECONDS, seconds));
	}

	// 다운로드 응답 전달용 내부 레코드
	public record DownloadedFile(String key, String contentType, byte[] content) {
	}
}
