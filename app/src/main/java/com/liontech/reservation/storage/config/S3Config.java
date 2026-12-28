/*
작성자: 최용건
작성일: 2026-12-21
설명: MinIO 및 AWS S3 호환 S3Client·S3Presigner 빈 설정
2026-12-21 수정: S3 자격 증명 미설정 시 DefaultCredentialsProvider 폴백으로 앱 기동 보장
*/
package com.liontech.reservation.storage.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

// AWS SDK v2 S3 클라이언트 및 사전 서명 URL 생성기 빈 구성
@Configuration
public class S3Config {

	private final String endpoint;
	private final String region;
	private final String accessKey;
	private final String secretKey;
	private final boolean pathStyleAccess;

	// application.yml storage.s3 속성 주입 생성자
	public S3Config(
			@Value("${storage.s3.endpoint:}") String endpoint,
			@Value("${storage.s3.region}") String region,
			@Value("${storage.s3.access-key:}") String accessKey,
			@Value("${storage.s3.secret-key:}") String secretKey,
			@Value("${storage.s3.path-style-access:true}") boolean pathStyleAccess
	) {
		this.endpoint = endpoint;
		this.region = region;
		this.accessKey = accessKey;
		this.secretKey = secretKey;
		this.pathStyleAccess = pathStyleAccess;
	}

	// 커스텀 엔드포인트 및 Path-Style 옵션을 적용한 S3Client 빈 생성
	@Bean(destroyMethod = "close")
	public S3Client s3Client() {
		S3ClientBuilder builder = S3Client.builder()
				.region(Region.of(region))
				.credentialsProvider(credentialsProvider())
				.forcePathStyle(pathStyleAccess);
		if (hasEndpoint()) {
			builder.endpointOverride(URI.create(endpoint));
		}
		return builder.build();
	}

	// 다운로드 Presigned URL 발급용 S3Presigner 빈 생성
	@Bean(destroyMethod = "close")
	public S3Presigner s3Presigner() {
		S3Presigner.Builder builder = S3Presigner.builder()
				.region(Region.of(region))
				.credentialsProvider(credentialsProvider())
				.serviceConfiguration(S3Configuration.builder()
						.pathStyleAccessEnabled(pathStyleAccess)
						.build());
		if (hasEndpoint()) {
			builder.endpointOverride(URI.create(endpoint));
		}
		return builder.build();
	}

	// 정적 자격 증명 설정 시 StaticCredentialsProvider, 미설정 시 지연 평가 DefaultCredentialsProvider 반환
	private AwsCredentialsProvider credentialsProvider() {
		if (accessKey != null && !accessKey.isBlank() && secretKey != null && !secretKey.isBlank()) {
			return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
		}
		return DefaultCredentialsProvider.create();
	}

	// 로컬 MinIO 등 커스텀 엔드포인트 지정 여부 확인
	private boolean hasEndpoint() {
		return endpoint != null && !endpoint.isBlank();
	}
}
