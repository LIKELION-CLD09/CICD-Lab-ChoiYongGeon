# 작성자: 최용건
# 작성일: 2026-12-17
# 설명: 반복 HTTP 요청을 전송해 Nginx Ingress Canary(v1/v2) 트래픽 분산 비율을 측정하는 검증 스크립트

param(
    # 요청 대상 Ingress /health URL 지정
    [string]$Url = "http://127.0.0.1:18080/health",
    # Ingress 가상 호스트 매칭용 Host 헤더 지정
    [string]$HostHeader = "reservation.local",
    # 반복 요청 총 횟수 지정
    [int]$Count = 100
)

$ErrorActionPreference = "Stop"

# 버전별 응답 건수 및 오류 건수 카운터 초기화
$v1Count = 0
$v2Count = 0
$otherCount = 0
$errorCount = 0
$headers = @{ Host = $HostHeader }

Write-Host "=== Canary 트래픽 분산 테스트 시작 ($Count 회) ===" -ForegroundColor Cyan
Write-Host "대상 URL: $Url | Host: $HostHeader"

# 지정 횟수만큼 반복 요청을 전송해 응답 버전(v1/v2) 집계
for ($i = 1; $i -le $Count; $i++) {
    try {
        $response = Invoke-WebRequest -Uri $Url -Headers $headers -UseBasicParsing -TimeoutSec 5
        if ($response.StatusCode -ne 200) {
            $errorCount++
            continue
        }
        $payload = $response.Content | ConvertFrom-Json
        if ($payload.version -eq "v1") {
            $v1Count++
        } elseif ($payload.version -eq "v2") {
            $v2Count++
        } else {
            $otherCount++
        }
    } catch {
        $errorCount++
    }
}

# 전체 요청 대비 버전별 백분율 계산 및 결과 요약 출력
$v1Pct = if ($Count -gt 0) { [math]::Round(($v1Count / $Count) * 100, 1) } else { 0 }
$v2Pct = if ($Count -gt 0) { [math]::Round(($v2Count / $Count) * 100, 1) } else { 0 }

Write-Host "결과 요약 -> 총 요청: $Count | v1: $v1Count ($v1Pct%) | v2: $v2Count ($v2Pct%) | 기타: $otherCount | 오류: $errorCount" -ForegroundColor Green

# 단 1건의 오류라도 발생한 경우 비정상 종료 코드 반환
if ($errorCount -gt 0) {
    exit 1
}
exit 0
