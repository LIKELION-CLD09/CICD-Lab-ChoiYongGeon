# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: Minikube Helm 애드온 설치용 Helm Provider 설정

# Terraform 최소 버전 및 Helm Provider 버전 제약 선언
terraform {
  required_version = ">= 1.6.0"

  required_providers {
    helm = {
      source  = "hashicorp/helm"
      version = "~> 2.13"
    }
  }
}

# 로컬 Minikube kubeconfig 연동 Helm Provider 설정
provider "helm" {
  kubernetes {
    config_path    = var.kubeconfig_path
    config_context = var.kube_context
  }
}
