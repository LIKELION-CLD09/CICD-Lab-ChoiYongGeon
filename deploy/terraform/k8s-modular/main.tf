# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: Workspace 및 tfvars 기반 modules/app 재사용 모듈 호출 구성

# 현재 워크스페이스와 입력 변수를 조합해 환경별 유효 값 계산
locals {
  env                 = terraform.workspace
  effective_namespace = coalesce(var.namespace, local.env == "default" ? "tf-modular-lab" : "tf-app-${local.env}")
  effective_replicas  = coalesce(var.replicas, local.env == "prod" ? 3 : 1)
  effective_version   = coalesce(var.app_version, local.env == "default" ? "v1" : "v1-${local.env}")
  effective_slot      = "terraform-${local.env}"
  effective_host      = coalesce(var.ingress_host, local.env == "default" ? "modular.localhost" : "${local.env}.tf.localhost")
}

# 공통 애플리케이션 배포 모듈 호출
module "spring_app" {
  source = "./modules/app"

  namespace                       = local.effective_namespace
  app_name                        = var.app_name
  image                           = var.image
  replicas                        = local.effective_replicas
  app_version                     = local.effective_version
  app_slot                        = local.effective_slot
  ingress_host                    = local.effective_host
  db_url                          = var.db_url
  jwt_expiration_millis           = var.jwt_expiration_millis
  reservation_automation_start_at = var.reservation_automation_start_at
  db_username                     = var.db_username
  db_password                     = var.db_password
  jwt_secret                      = var.jwt_secret
  seed_password                   = var.seed_password
}
