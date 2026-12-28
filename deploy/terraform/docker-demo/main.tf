# 작성자: 최용건
# 작성일: 2026-12-22
# 설명: Docker Provider 기반 네트워크·이미지·Nginx 컨테이너 인프라 선언

# Terraform 최소 버전 및 Docker Provider 플러그인 제약 선언
terraform {
  required_version = ">= 1.5.0"

  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "~> 3.0.2"
    }
  }
}

# Windows Docker Desktop Named Pipe 접속 설정
provider "docker" {
  host = var.docker_host
}

# 전용 Docker 네트워크 리소스 선언
resource "docker_network" "lab_net" {
  name = var.network_name
}

# Nginx 이미지 로컬 풀 리소스 선언
resource "docker_image" "nginx" {
  name         = var.image_name
  keep_locally = true
}

# Nginx 웹 컨테이너 리소스 선언(이미지·네트워크 암묵적 의존성 연결)
resource "docker_container" "web" {
  name  = var.container_name
  image = docker_image.nginx.image_id

  ports {
    internal = 80
    external = var.external_port
  }

  networks_advanced {
    name = docker_network.lab_net.name
  }
}
