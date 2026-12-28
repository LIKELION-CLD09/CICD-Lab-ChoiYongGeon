# 작성자: 최용건
# 작성일: 2026-12-23
# 설명: 로컬 MinIO를 Terraform S3 Remote State Backend로 연결하는 설정

# MinIO S3 호환 원격 상태 저장소 선언(자격 증명은 AWS_ACCESS_KEY_ID·AWS_SECRET_ACCESS_KEY 환경 변수 주입)
terraform {
  backend "s3" {
    bucket = "terraform-state"
    key    = "k8s-app/terraform.tfstate"
    region = "ap-northeast-2"

    # 로컬 MinIO S3 API 엔드포인트 지정(Terraform 1.6+ 표준 문법)
    endpoints = {
      s3 = "http://localhost:9000"
    }

    # AWS 계정·메타데이터 검증 생략 및 Path-Style 주소 방식 활성화
    skip_credentials_validation = true
    skip_metadata_api_check     = true
    skip_region_validation      = true
    skip_requesting_account_id  = true
    use_path_style              = true
  }
}
