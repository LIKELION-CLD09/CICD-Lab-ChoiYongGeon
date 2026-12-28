# 작성자: 최용건
# 작성일: 2026-12-22
# 설명: Minikube 클러스터 Namespace·ConfigMap·Secret·Deployment·Service·Ingress 인프라 코드

# Terraform 실습 격리 네임스페이스 선언
resource "kubernetes_namespace" "tf_lab" {
  metadata {
    name = var.namespace
  }
}

# 비민감 애플리케이션 환경 변수 ConfigMap 선언
resource "kubernetes_config_map" "app_config" {
  metadata {
    name      = "${var.app_name}-config"
    namespace = kubernetes_namespace.tf_lab.metadata[0].name
  }

  data = {
    DB_URL                          = var.db_url
    JWT_EXPIRATION_MILLIS           = var.jwt_expiration_millis
    RESERVATION_AUTOMATION_START_AT = var.reservation_automation_start_at
    APP_VERSION                     = var.app_version
    APP_SLOT                        = var.app_slot
    APP_HEALTHY                     = "true"
    TZ                              = "Asia/Seoul"
  }
}

# 최소 권한 원칙 기반 필수 4개 민감 키 Secret 선언
resource "kubernetes_secret" "app_secret" {
  metadata {
    name      = "${var.app_name}-secret"
    namespace = kubernetes_namespace.tf_lab.metadata[0].name
  }

  type = "Opaque"

  data = {
    DB_USERNAME   = var.db_username
    DB_PASSWORD   = var.db_password
    JWT_SECRET    = var.jwt_secret
    SEED_PASSWORD = var.seed_password
  }
}

# Spring Boot 애플리케이션 Deployment 선언
resource "kubernetes_deployment" "reservation_app" {
  metadata {
    name      = var.app_name
    namespace = kubernetes_namespace.tf_lab.metadata[0].name
    labels = {
      app        = var.app_name
      managed_by = "terraform"
    }
  }

  spec {
    replicas = var.replicas

    selector {
      match_labels = {
        app = var.app_name
      }
    }

    template {
      metadata {
        labels = {
          app        = var.app_name
          managed_by = "terraform"
        }
      }

      spec {
        container {
          name              = var.app_name
          image             = var.app_image
          image_pull_policy = "IfNotPresent"

          port {
            container_port = 8080
          }

          env_from {
            config_map_ref {
              name = kubernetes_config_map.app_config.metadata[0].name
            }
          }

          env_from {
            secret_ref {
              name = kubernetes_secret.app_secret.metadata[0].name
            }
          }

          # 트래픽 수신 준비 상태 점검용 Readiness Probe 설정
          readiness_probe {
            http_get {
              path = "/health"
              port = 8080
            }
            initial_delay_seconds = 15
            period_seconds        = 5
            timeout_seconds       = 3
            failure_threshold     = 12
          }

          # 프로세스 생존 여부 점검용 Liveness Probe 설정
          liveness_probe {
            http_get {
              path = "/health"
              port = 8080
            }
            initial_delay_seconds = 30
            period_seconds        = 10
            timeout_seconds       = 3
            failure_threshold     = 6
          }

          # Pod당 메모리·CPU 요청 및 상한 설정
          resources {
            requests = {
              memory = "256Mi"
              cpu    = "100m"
            }
            limits = {
              memory = "512Mi"
              cpu    = "500m"
            }
          }
        }
      }
    }
  }
}

# 클러스터 내부 접근용 ClusterIP Service 선언
resource "kubernetes_service" "reservation_app_svc" {
  metadata {
    name      = "${var.app_name}-svc"
    namespace = kubernetes_namespace.tf_lab.metadata[0].name
  }

  spec {
    type = "ClusterIP"

    selector = {
      app = var.app_name
    }

    port {
      name        = "http"
      port        = 80
      target_port = 8080
    }
  }
}

# Nginx Ingress Controller 라우팅 리소스 선언
resource "kubernetes_ingress_v1" "reservation_app_ingress" {
  metadata {
    name      = "${var.app_name}-ingress"
    namespace = kubernetes_namespace.tf_lab.metadata[0].name
  }

  spec {
    ingress_class_name = "nginx"

    rule {
      host = var.ingress_host

      http {
        path {
          path      = "/"
          path_type = "Prefix"

          backend {
            service {
              name = kubernetes_service.reservation_app_svc.metadata[0].name
              port {
                number = 80
              }
            }
          }
        }
      }
    }
  }
}
