# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: 재사용 애플리케이션 배포 모듈(modules/app) 입력 변수 정의

# 배포 대상 Kubernetes 네임스페이스 변수
variable "namespace" {
  description = "리소스를 생성할 네임스페이스 이름"
  type        = string
}

# 애플리케이션 Deployment 및 Service 기본 이름 변수
variable "app_name" {
  description = "애플리케이션 리소스 이름"
  type        = string
  default     = "reservation-app"
}

# 컨테이너 이미지 이름 및 태그 변수
variable "image" {
  description = "애플리케이션 컨테이너 이미지"
  type        = string
  default     = "reservation-app:v1"
}

# 파드 복제본 수 변수
variable "replicas" {
  description = "Deployment 복제본 수"
  type        = number
  default     = 2
}

# 헬스체크 응답용 버전 식별 변수
variable "app_version" {
  description = "애플리케이션 버전 식별 값"
  type        = string
  default     = "v1"
}

# 헬스체크 응답용 배포 슬롯 식별 변수
variable "app_slot" {
  description = "애플리케이션 슬롯 식별 값"
  type        = string
  default     = "terraform-module"
}

# Nginx Ingress 가상 호스트 변수
variable "ingress_host" {
  description = "Ingress 라우팅 호스트 이름"
  type        = string
}

# 클러스터 내부 MySQL JDBC 접속 URL 변수
variable "db_url" {
  description = "MySQL JDBC 접속 URL"
  type        = string
  default     = "jdbc:mysql://mysql.reservation.svc.cluster.local:3306/reservation"
}

# JWT 만료 시간(밀리초) 변수
variable "jwt_expiration_millis" {
  description = "JWT 토큰 만료 시간"
  type        = string
  default     = "3600000"
}

# 예약 자동화 스케줄러 기준 시각 변수
variable "reservation_automation_start_at" {
  description = "예약 자동화 기준 시각"
  type        = string
  default     = "2026-01-01T00:00:00"
}

# 민감 데이터베이스 계정명 변수
variable "db_username" {
  description = "MySQL 애플리케이션 계정명"
  type        = string
  sensitive   = true
}

# 민감 데이터베이스 비밀번호 변수
variable "db_password" {
  description = "MySQL 애플리케이션 비밀번호"
  type        = string
  sensitive   = true
}

# 민감 JWT 서명 비밀키 변수
variable "jwt_secret" {
  description = "JWT 서명 비밀키"
  type        = string
  sensitive   = true
}

# 민감 초기 시드 비밀번호 변수
variable "seed_password" {
  description = "초기 시드 계정 비밀번호"
  type        = string
  sensitive   = true
}
