# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: Spring Boot 앱 배포용 Kubernetes 6대 리소스 재사용 모듈 정의

# 환경별 격리 네임스페이스 선언
resource "kubernetes_namespace" "this" {
  metadata {
    name = var.namespace
  }
}

# 비민감 애플리케이션 설정 ConfigMap 선언
resource "kubernetes_config_map" "this" {
  metadata {
    name      = "${var.app_name}-config"
    namespace = kubernetes_namespace.this.metadata[0].name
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

# 최소 권한 필수 4개 민감 키 Secret 선언
resource "kubernetes_secret" "this" {
  metadata {
    name      = "${var.app_name}-secret"
    namespace = kubernetes_namespace.this.metadata[0].name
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
resource "kubernetes_deployment" "this" {
  metadata {
    name      = var.app_name
    namespace = kubernetes_namespace.this.metadata[0].name
    labels = {
      app        = var.app_name
      managed_by = "terraform-module"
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
          managed_by = "terraform-module"
        }
      }

      spec {
        container {
          name              = var.app_name
          image             = var.image
          image_pull_policy = "IfNotPresent"

          port {
            container_port = 8080
          }

          env_from {
            config_map_ref {
              name = kubernetes_config_map.this.metadata[0].name
            }
          }

          env_from {
            secret_ref {
              name = kubernetes_secret.this.metadata[0].name
            }
          }

          # 트래픽 수신 준비 점검용 Readiness Probe 설정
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

          # 프로세스 생존 점검용 Liveness Probe 설정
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

# 내부 트래픽 전달용 ClusterIP Service 선언
resource "kubernetes_service" "this" {
  metadata {
    name      = "${var.app_name}-svc"
    namespace = kubernetes_namespace.this.metadata[0].name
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

# Nginx Ingress Controller 라우팅 규칙 선언
resource "kubernetes_ingress_v1" "this" {
  metadata {
    name      = "${var.app_name}-ingress"
    namespace = kubernetes_namespace.this.metadata[0].name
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
              name = kubernetes_service.this.metadata[0].name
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
