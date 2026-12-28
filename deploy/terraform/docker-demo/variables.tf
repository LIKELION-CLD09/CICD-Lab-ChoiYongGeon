# 작성자: 최용건
# 작성일: 2026-12-22
# 설명: Docker Provider 실습용 입력 변수 정의

# Windows Docker Desktop Named Pipe 연결 경로 변수
variable "docker_host" {
  description = "Docker 엔진 접속 경로"
  type        = string
  default     = "npipe:////./pipe/docker_engine"
}

# 생성할 Docker 브리지 네트워크 이름 변수
variable "network_name" {
  description = "Docker 네트워크 이름"
  type        = string
  default     = "tf-docker-demo-net"
}

# 사용할 Nginx 컨테이너 이미지 태그 변수
variable "image_name" {
  description = "컨테이너 이미지 이름 및 태그"
  type        = string
  default     = "nginx:1.27-alpine"
}

# 생성할 Nginx 컨테이너 이름 변수
variable "container_name" {
  description = "Nginx 컨테이너 이름"
  type        = string
  default     = "tf-nginx-demo"
}

# 호스트 외부 노출 포트 변수 및 유효 범위 검증
variable "external_port" {
  description = "호스트 외부 바인딩 포트"
  type        = number
  default     = 8088

  validation {
    condition     = var.external_port >= 1024 && var.external_port <= 65535
    error_message = "외부 포트는 1024 이상 65535 이하 범위 필요"
  }
}
