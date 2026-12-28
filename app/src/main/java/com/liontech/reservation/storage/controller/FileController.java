/*
작성자: 최용건
작성일: 2026-12-21
설명: MinIO(S3 호환) 파일 업로드·목록·다운로드·Presigned URL·삭제 REST API 컨트롤러
*/
package com.liontech.reservation.storage.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.liontech.reservation.storage.dto.FileItemResponse;
import com.liontech.reservation.storage.dto.FileUploadResponse;
import com.liontech.reservation.storage.dto.PresignedUrlResponse;
import com.liontech.reservation.storage.service.S3StorageService;
import com.liontech.reservation.storage.service.S3StorageService.DownloadedFile;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

// JWT 인증 보호 대상 객체 스토리지 파일 API 엔드포인트 정의
@RestController
@RequestMapping("/api/files")
@SecurityRequirement(name = "bearerAuth")
public class FileController {

	private final S3StorageService storageService;

	// 스토리지 서비스 의존성 주입 생성자
	public FileController(S3StorageService storageService) {
		this.storageService = storageService;
	}

	// 멀티파트 파일 업로드 처리 및 201 응답 반환
	@PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<FileUploadResponse> upload(@RequestParam("file") MultipartFile file) {
		FileUploadResponse response = storageService.upload(file);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	// 버킷 내 파일 목록 조회
	@GetMapping
	public List<FileItemResponse> list() {
		return storageService.list();
	}

	// 파일 키 기준 객체 다운로드 및 RFC 5987 안전 헤더 부여
	@GetMapping("/{key}")
	public ResponseEntity<byte[]> download(@PathVariable String key) {
		DownloadedFile downloaded = storageService.download(key);
		ContentDisposition disposition = ContentDisposition.attachment()
				.filename(downloaded.key(), StandardCharsets.UTF_8)
				.build();
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.contentType(MediaType.parseMediaType(downloaded.contentType()))
				.body(downloaded.content());
	}

	// 제한 시간 다운로드용 Presigned URL 발급
	@GetMapping("/{key}/presigned-url")
	public PresignedUrlResponse presignedUrl(
			@PathVariable String key,
			@RequestParam(value = "expiresIn", required = false) Long expiresIn
	) {
		return storageService.createPresignedDownloadUrl(key, expiresIn);
	}

	// 파일 키 기준 버킷 객체 삭제 및 204 응답 반환
	@DeleteMapping("/{key}")
	public ResponseEntity<Void> delete(@PathVariable String key) {
		storageService.delete(key);
		return ResponseEntity.noContent().build();
	}
}
