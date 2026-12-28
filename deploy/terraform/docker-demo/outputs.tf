# 작성자: 최용건
# 작성일: 2026-12-22
# 설명: Docker Provider 실습 생성 리소스 출력값 정의

# 생성된 Nginx 컨테이너 ID 출력
output "container_id" {
  description = "생성된 Nginx 컨테이너 ID"
  value       = docker_container.web.id
}

# 생성된 Docker 네트워크 이름 출력
output "network_name" {
  description = "생성된 Docker 네트워크 이름"
  value       = docker_network.lab_net.name
}

# 로컬 브라우저 접속 URL 출력
output "service_url" {
  description = "Nginx 서비스 접속 주소"
  value       = "http://localhost:${var.external_port}"
}
