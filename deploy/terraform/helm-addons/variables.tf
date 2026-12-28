# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: Helm Provider 애드온 스택 입력 변수 정의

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

# 관측성 애드온 배포 네임스페이스 변수
variable "namespace" {
  description = "Helm 애드온 배포 네임스페이스"
  type        = string
  default     = "observability"
}

# kube-state-metrics Helm Chart 버전 변수
variable "kube_state_metrics_version" {
  description = "kube-state-metrics Chart 고정 버전"
  type        = string
  default     = "5.25.1"
}

# Grafana Helm Chart 버전 변수
variable "grafana_version" {
  description = "Grafana Chart 고정 버전"
  type        = string
  default     = "8.4.5"
}

# Grafana 관리자 비밀번호 민감 변수(TF_VAR 또는 tfvars 주입 전용)
variable "grafana_admin_password" {
  description = "Grafana 관리자 비밀번호"
  type        = string
  sensitive   = true
}
