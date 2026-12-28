# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: Helm Provider 기반 kube-state-metrics 및 Grafana 경량 설치 구성

# 클러스터 상태 메트릭 수집기 kube-state-metrics Helm 릴리스 선언
resource "helm_release" "kube_state_metrics" {
  name             = "kube-state-metrics"
  repository       = "https://prometheus-community.github.io/helm-charts"
  chart            = "kube-state-metrics"
  version          = var.kube_state_metrics_version
  namespace        = var.namespace
  create_namespace = true
  timeout          = 600

  # Minikube 자원 절약용 최소 CPU 요청량 설정
  set {
    name  = "resources.requests.cpu"
    value = "50m"
  }

  # Minikube 자원 절약용 최소 메모리 요청량 설정
  set {
    name  = "resources.requests.memory"
    value = "64Mi"
  }
}

# 시각화 대시보드 Grafana 경량 Helm 릴리스 선언
resource "helm_release" "grafana" {
  name             = "grafana"
  repository       = "https://grafana.github.io/helm-charts"
  chart            = "grafana"
  version          = var.grafana_version
  namespace        = var.namespace
  create_namespace = true
  timeout          = 600

  # 민감 관리자 비밀번호 마스킹 주입
  set_sensitive {
    name  = "adminPassword"
    value = var.grafana_admin_password
  }

  # Minikube 자원 절약용 최소 CPU 요청량 설정
  set {
    name  = "resources.requests.cpu"
    value = "100m"
  }

  # Minikube 자원 절약용 최소 메모리 요청량 설정
  set {
    name  = "resources.requests.memory"
    value = "128Mi"
  }

  # 실습 환경 영속 볼륨 비활성화 설정
  set {
    name  = "persistence.enabled"
    value = "false"
  }
}
