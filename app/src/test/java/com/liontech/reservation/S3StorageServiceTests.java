/*
작성자: 최용건
작성일: 2026-12-21
설명: S3Config 빈 자격 증명 폴백 및 S3StorageService 스트림 종료·페이지네이션·키 정제 회귀 테스트
*/
package com.liontech.reservation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.liontech.reservation.storage.config.S3Config;
import com.liontech.reservation.storage.dto.FileItemResponse;
import com.liontech.reservation.storage.dto.FileUploadResponse;
import com.liontech.reservation.storage.service.S3StorageService;
import com.liontech.reservation.storage.service.S3StorageService.DownloadedFile;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// S3 스토리지 서비스 리뷰 지적 사항 4건 회귀 검증 테스트 클래스
class S3StorageServiceTests {

	// 빈 자격 증명 설정 시 S3Client·S3Presigner 빈 생성 예외 미발생 검증
	@Test
	void s3ConfigCreatesClientsWithoutStaticCredentials() {
		S3Config config = new S3Config("http://localhost:9000", "ap-northeast-2", "", "", true);
		try (S3Client client = config.s3Client(); S3Presigner presigner = config.s3Presigner()) {
			assertTrue(client != null && presigner != null);
		}
	}

	// 업로드 성공 시 멀티파트 입력 스트림 자동 종료 검증
	@Test
	void uploadClosesInputStreamOnSuccess() throws Exception {
		S3Client s3Client = mock(S3Client.class);
		S3Presigner s3Presigner = mock(S3Presigner.class);
		S3StorageService service = new S3StorageService(s3Client, s3Presigner, "test-bucket", 300);

		AtomicBoolean closed = new AtomicBoolean(false);
		byte[] bytes = "stream-test".getBytes(StandardCharsets.UTF_8);
		MultipartFile file = trackingFile("note.txt", "text/plain", bytes, closed);
		when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
				.thenReturn(PutObjectResponse.builder().build());

		FileUploadResponse response = service.upload(file);
		assertEquals("test-bucket", response.bucket());
		assertTrue(closed.get());
	}

	// 업로드 실패(예외) 시에도 멀티파트 입력 스트림 자동 종료 검증
	@Test
	void uploadClosesInputStreamOnFailure() throws Exception {
		S3Client s3Client = mock(S3Client.class);
		S3Presigner s3Presigner = mock(S3Presigner.class);
		S3StorageService service = new S3StorageService(s3Client, s3Presigner, "test-bucket", 300);

		AtomicBoolean closed = new AtomicBoolean(false);
		byte[] bytes = "stream-fail".getBytes(StandardCharsets.UTF_8);
		MultipartFile file = trackingFile("fail.txt", "text/plain", bytes, closed);
		when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
				.thenThrow(new RuntimeException("S3 putObject failure"));

		assertThrows(RuntimeException.class, () -> service.upload(file));
		assertTrue(closed.get());
	}

	// listObjectsV2Paginator 기반 다중 페이지 전체 객체 조회 검증
	@Test
	void listCollectsAllPagesUsingPaginator() {
		S3Client s3Client = mock(S3Client.class);
		S3Presigner s3Presigner = mock(S3Presigner.class);
		S3StorageService service = new S3StorageService(s3Client, s3Presigner, "test-bucket", 300);

		Instant now = Instant.parse("2026-12-21T00:00:00Z");
		ListObjectsV2Response page1 = ListObjectsV2Response.builder()
				.isTruncated(true)
				.nextContinuationToken("page-2")
				.contents(S3Object.builder().key("first.txt").size(10L).lastModified(now).build())
				.build();
		ListObjectsV2Response page2 = ListObjectsV2Response.builder()
				.isTruncated(false)
				.contents(S3Object.builder().key("second.txt").size(20L).lastModified(now).build())
				.build();

		when(s3Client.listObjectsV2Paginator(any(ListObjectsV2Request.class))).thenCallRealMethod();
		when(s3Client.listObjectsV2(argThat((ListObjectsV2Request req) -> req != null && req.continuationToken() == null)))
				.thenReturn(page1);
		when(s3Client.listObjectsV2(argThat((ListObjectsV2Request req) -> req != null && "page-2".equals(req.continuationToken()))))
				.thenReturn(page2);

		List<FileItemResponse> items = service.list();
		assertEquals(2, items.size());
		assertEquals("first.txt", items.get(0).key());
		assertEquals("second.txt", items.get(1).key());
	}

	// 연속 점(..) 및 제어 문자 포함 파일명 정제 후 동일 키 다운로드 호환성 검증
	@Test
	void uploadedSanitizedKeysRemainUsableForDownload() throws Exception {
		S3Client s3Client = mock(S3Client.class);
		S3Presigner s3Presigner = mock(S3Presigner.class);
		S3StorageService service = new S3StorageService(s3Client, s3Presigner, "test-bucket", 300);

		byte[] bytes = "sanitized".getBytes(StandardCharsets.UTF_8);
		when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
				.thenReturn(PutObjectResponse.builder().build());
		when(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
				.thenReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().contentType("text/plain").build(), bytes));

		List<String> riskyNames = List.of("report..txt", "bad\u0000name\u0007\u007f..txt");
		for (String name : riskyNames) {
			MultipartFile file = trackingFile(name, "text/plain", bytes, new AtomicBoolean(false));
			FileUploadResponse uploaded = service.upload(file);
			String key = uploaded.key();
			assertFalse(key.contains(".."));
			assertTrue(key.chars().noneMatch(ch -> ch < 32 || ch == 127));

			DownloadedFile downloaded = service.download(key);
			assertEquals(key, downloaded.key());
			assertArrayEquals(bytes, downloaded.content());
		}
	}

	// close() 호출 여부를 추적하는 테스트용 MultipartFile 생성 보조 메서드
	private MultipartFile trackingFile(String filename, String contentType, byte[] bytes, AtomicBoolean closed)
			throws IOException {
		MultipartFile file = mock(MultipartFile.class);
		when(file.isEmpty()).thenReturn(false);
		when(file.getOriginalFilename()).thenReturn(filename);
		when(file.getContentType()).thenReturn(contentType);
		when(file.getSize()).thenReturn((long) bytes.length);
		when(file.getInputStream()).thenReturn(new ByteArrayInputStream(bytes) {
			@Override
			public void close() throws IOException {
				closed.set(true);
				super.close();
			}
		});
		return file;
	}
}
