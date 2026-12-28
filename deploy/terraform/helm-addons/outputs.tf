# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: Helm Provider 애드온 배포 출력값 정의

# 애드온 배포 네임스페이스 출력
output "observability_namespace" {
  description = "Helm 애드온 네임스페이스"
  value       = var.namespace
}

# 설치된 kube-state-metrics 릴리스 이름 출력
output "kube_state_metrics_release" {
  description = "kube-state-metrics 릴리스 이름"
  value       = helm_release.kube_state_metrics.name
}

# 설치된 Grafana 릴리스 이름 출력
output "grafana_release" {
  description = "Grafana 릴리스 이름"
  value       = helm_release.grafana.name
}

# Grafana 웹 대시보드 포트포워딩 명령 출력
output "grafana_port_forward_cmd" {
  description = "Grafana 포트포워딩 접속 명령"
  value       = "kubectl port-forward svc/grafana 3000:80 -n ${var.namespace}"
}
