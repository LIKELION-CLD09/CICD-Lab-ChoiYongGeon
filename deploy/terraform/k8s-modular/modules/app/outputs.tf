# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: 재사용 애플리케이션 모듈(modules/app) 출력값 정의

# 생성된 네임스페이스 이름 출력
output "namespace" {
  description = "배포된 네임스페이스 이름"
  value       = kubernetes_namespace.this.metadata[0].name
}

# 생성된 Deployment 이름 출력
output "deployment_name" {
  description = "배포된 Deployment 이름"
  value       = kubernetes_deployment.this.metadata[0].name
}

# 생성된 Service 이름 출력
output "service_name" {
  description = "배포된 ClusterIP Service 이름"
  value       = kubernetes_service.this.metadata[0].name
}

# 설정된 Ingress 가상 호스트 출력
output "ingress_host" {
  description = "Nginx Ingress 호스트 이름"
  value       = var.ingress_host
}

# 배포된 복제본 수 출력
output "replicas" {
  description = "설정된 Deployment 복제본 수"
  value       = var.replicas
}
