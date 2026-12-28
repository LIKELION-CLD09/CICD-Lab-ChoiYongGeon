# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: 모듈화 Kubernetes 루트 프로젝트 출력값 정의

# 현재 활성 Terraform 워크스페이스 출력
output "workspace" {
  description = "활성 Terraform 워크스페이스"
  value       = terraform.workspace
}

# 배포된 네임스페이스 이름 출력
output "deployed_namespace" {
  description = "배포된 네임스페이스 이름"
  value       = module.spring_app.namespace
}

# 배포된 서비스 이름 출력
output "deployed_service" {
  description = "배포된 ClusterIP Service 이름"
  value       = module.spring_app.service_name
}

# 배포된 파드 복제본 수 출력
output "deployed_replicas" {
  description = "설정된 Deployment 복제본 수"
  value       = module.spring_app.replicas
}

# 설정된 Ingress 가상 호스트 출력
output "ingress_host" {
  description = "Nginx Ingress 호스트 이름"
  value       = module.spring_app.ingress_host
}

# 헬스체크 검증용 curl 명령 출력
output "test_command" {
  description = "Ingress 경유 헬스체크 명령"
  value       = "curl.exe -H \"Host: ${module.spring_app.ingress_host}\" http://localhost/health"
}
