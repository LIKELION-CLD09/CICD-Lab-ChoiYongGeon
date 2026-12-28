# 작성자: 최용건
# 작성일: 2026-12-22
# 설명: Kubernetes Provider 배포 리소스 출력값 정의

# 생성된 실습 네임스페이스 이름 출력
output "namespace" {
  description = "생성된 Kubernetes 네임스페이스"
  value       = kubernetes_namespace.tf_lab.metadata[0].name
}

# 생성된 애플리케이션 Deployment 이름 출력
output "deployment_name" {
  description = "생성된 Deployment 이름"
  value       = kubernetes_deployment.reservation_app.metadata[0].name
}

# 생성된 애플리케이션 Service 이름 출력
output "service_name" {
  description = "생성된 ClusterIP Service 이름"
  value       = kubernetes_service.reservation_app_svc.metadata[0].name
}

# 설정된 Ingress 가상 호스트 출력
output "ingress_host" {
  description = "Nginx Ingress 호스트 이름"
  value       = kubernetes_ingress_v1.reservation_app_ingress.spec[0].rule[0].host
}

# 헬스체크 검증 URL 출력
output "health_check_url" {
  description = "애플리케이션 헬스체크 URL"
  value       = "http://${kubernetes_ingress_v1.reservation_app_ingress.spec[0].rule[0].host}/health"
}
