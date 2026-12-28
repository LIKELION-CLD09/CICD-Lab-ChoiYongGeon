# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: 모듈화 Kubernetes 루트 프로젝트 입력 변수 정의

# kubeconfig 파일 경로 변수
variable "kubeconfig_path" {
  description = "로컬 kubeconfig 파일 경로"
  type        = string
  default     = "~/.kube/config"
}

# 대상 클러스터 컨텍스트 변수
variable "kube_context" {
  description = "접속할 kubeconfig 컨텍스트 이름"
  type        = string
  default     = "minikube"
}

# 워크스페이스 기본값 재정의용 선택 네임스페이스 변수
variable "namespace" {
  description = "명시적 네임스페이스 이름(미지정 시 워크스페이스 기준 자동 결정)"
  type        = string
  default     = null
}

# 애플리케이션 기본 이름 변수
variable "app_name" {
  description = "애플리케이션 Deployment 및 Service 이름"
  type        = string
  default     = "reservation-app"
}

# 컨테이너 이미지 이름 및 태그 변수
variable "image" {
  description = "애플리케이션 컨테이너 이미지"
  type        = string
  default     = "reservation-app:v1"
}

# 워크스페이스 기본값 재정의용 선택 복제본 수 변수
variable "replicas" {
  description = "복제본 수(미지정 시 prod 3, 그 외 1)"
  type        = number
  default     = null
}

# 워크스페이스 기본값 재정의용 선택 버전 식별 변수
variable "app_version" {
  description = "애플리케이션 버전 식별 값"
  type        = string
  default     = null
}

# 워크스페이스 기본값 재정의용 선택 Ingress 호스트 변수
variable "ingress_host" {
  description = "Nginx Ingress 호스트 이름"
  type        = string
  default     = null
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

# 예약 자동화 기준 시각 변수
variable "reservation_automation_start_at" {
  description = "예약 자동화 기준 시각"
  type        = string
  default     = "2026-01-01T00:00:00"
}

# 민감 데이터베이스 계정명 변수(TF_VAR 또는 tfvars 주입 전용)
variable "db_username" {
  description = "MySQL 애플리케이션 계정명"
  type        = string
  sensitive   = true
}

# 민감 데이터베이스 비밀번호 변수(TF_VAR 또는 tfvars 주입 전용)
variable "db_password" {
  description = "MySQL 애플리케이션 비밀번호"
  type        = string
  sensitive   = true
}

# 민감 JWT 서명 비밀키 변수(TF_VAR 또는 tfvars 주입 전용)
variable "jwt_secret" {
  description = "JWT 서명 비밀키"
  type        = string
  sensitive   = true
}

# 민감 초기 시드 비밀번호 변수(TF_VAR 또는 tfvars 주입 전용)
variable "seed_password" {
  description = "초기 시드 계정 비밀번호"
  type        = string
  sensitive   = true
}
