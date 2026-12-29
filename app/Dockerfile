# 작성자: 최용건
# 작성일: 2026-12-14
# 설명: Spring Boot 애플리케이션 Multi-stage 빌드 및 헬스체크 포함 런타임 이미지 정의
# 2026-12-14 수정: 노출 포트 및 헬스체크 포트를 8080으로 변경
# 2026-12-29 수정: Gradle 의존성 레이어 캐시 분리, 테스트 제외 JAR 빌드 및 비루트 사용자 실행 적용

# 1단계: Gradle 빌드용 JDK 스테이지 구성
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Gradle 래퍼 및 빌드 스크립트 복사
COPY gradlew build.gradle settings.gradle ./
COPY gradle ./gradle

# Windows 개행 문자(CRLF) 제거 및 실행 권한 부여
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew

# 소스 변경 시 의존성 재다운로드 방지를 위한 Gradle 의존성 사전 해결
RUN ./gradlew --no-daemon dependencies > /dev/null

# 애플리케이션 소스 복사 및 테스트 제외 실행 JAR 패키징 수행
COPY src ./src
RUN ./gradlew --no-daemon bootJar -x test

# 2단계: 경량 Alpine JRE 기반 런타임 스테이지 구성
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# 헬스체크용 curl 및 한국 시간대 설정용 tzdata 설치
RUN apk add --no-cache curl tzdata

# 컨테이너 런타임 보안 강화를 위한 비루트 사용자 생성
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# 빌드 인자 기반 버전·슬롯 및 타임존 환경 변수 정의
ARG APP_VERSION=v1
ENV APP_VERSION=${APP_VERSION} \
    APP_SLOT=local \
    TZ=Asia/Seoul

# 1단계 빌드 산출물 JAR 복사, 소유권 설정 및 비루트 사용자 전환
COPY --from=build --chown=appuser:appgroup /workspace/build/libs/*-SNAPSHOT.jar app.jar
USER appuser
EXPOSE 8080

# /health 엔드포인트 기반 컨테이너 상태 주기적 점검 정의
HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=6 \
    CMD curl -fsS http://127.0.0.1:8080/health || exit 1

# Spring Boot 애플리케이션 실행 명령 지정
ENTRYPOINT ["java", "-jar", "app.jar"]
