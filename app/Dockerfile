# 작성자: 최용건
# 작성일: 2026-12-14
# 설명: Spring Boot 애플리케이션 Multi-stage 빌드 및 헬스체크 포함 런타임 이미지 정의
# 2026-12-14 수정: 노출 포트 및 헬스체크 포트를 8080으로 변경

# 1단계: Gradle 빌드용 JDK 스테이지 구성
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Gradle 래퍼 및 빌드 스크립트 복사
COPY gradlew build.gradle settings.gradle ./
COPY gradle ./gradle

# Windows 개행 문자(CRLF) 제거 및 실행 권한 부여
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew

# 애플리케이션 소스 복사 및 실행 JAR 패키징 수행
COPY src ./src
RUN ./gradlew --no-daemon bootJar

# 2단계: 경량 Alpine JRE 기반 런타임 스테이지 구성
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# 헬스체크용 curl 및 한국 시간대 설정용 tzdata 설치
RUN apk add --no-cache curl tzdata

# 빌드 인자 기반 버전·슬롯 및 타임존 환경 변수 정의
ARG APP_VERSION=v1
ENV APP_VERSION=${APP_VERSION} \
    APP_SLOT=local \
    TZ=Asia/Seoul

# 1단계 빌드 산출물 JAR 복사 및 서비스 포트 노출
COPY --from=build /workspace/build/libs/*-SNAPSHOT.jar app.jar
EXPOSE 8080

# /health 엔드포인트 기반 컨테이너 상태 주기적 점검 정의
HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=6 \
    CMD curl -fsS http://127.0.0.1:8080/health || exit 1

# Spring Boot 애플리케이션 실행 명령 지정
ENTRYPOINT ["java", "-jar", "app.jar"]
