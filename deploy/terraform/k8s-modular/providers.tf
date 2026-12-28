# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: 모듈화 Kubernetes 프로젝트 Provider 및 버전 제약 설정

# Terraform 최소 버전 및 Kubernetes Provider 버전 제약 선언
terraform {
  required_version = ">= 1.6.0"

  required_providers {
    kubernetes = {
      source  = "hashicorp/kubernetes"
      version = "~> 2.31"
    }
  }
}

# 로컬 Minikube kubeconfig 컨텍스트 연동 설정
provider "kubernetes" {
  config_path    = var.kubeconfig_path
  config_context = var.kube_context
}
