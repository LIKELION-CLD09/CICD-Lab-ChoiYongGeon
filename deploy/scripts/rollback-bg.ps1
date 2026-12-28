# 작성자: 최용건
# 작성일: 2026-12-15
# 설명: Blue-Green 배포 실패 시 자동 롤백 및 운영자 수동 이전 슬롯 복구 스크립트

param(
    # 복구 대상 슬롯 지정(auto: 현재 활성 슬롯의 반대 슬롯으로 복구)
    [ValidateSet("auto", "blue", "green", "none")]
    [string]$TargetSlot = "auto",
    # 중지 또는 제거할 장애 슬롯 지정(미지정 시 auto 모드에서 현재 슬롯 자동 설정)
    [ValidateSet("", "blue", "green")]
    [string]$FailedSlot = "",
    # 장애 슬롯 컨테이너 제거 여부 스위치
    [switch]$RemoveFailed,
    # 복구 대상 슬롯 기동 후 헬스체크 최대 재시도 횟수 지정
    [int]$MaxRetries = 15,
    # 헬스체크 재시도 간격(초) 지정
    [int]$RetryIntervalSec = 2
)

$ErrorActionPreference = "Stop"

# 외부 CLI 실행 시 stderr 진행 로그 오탐 방지 및 종료 코드 검증
function Invoke-CheckedCommand {
    param(
        [scriptblock]$Command,
        [string]$ErrorMessage
    )
    $prevPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & $Command
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPreference
    }
    if ($exitCode -ne 0) {
        throw "$ErrorMessage (종료 코드: $exitCode)"
    }
}

# 지정한 Docker 컨테이너 실행 여부(true/false) 조회
function Test-ContainerRunning {
    param([string]$ContainerName)
    $prevPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $state = docker inspect --format "{{.State.Running}}" $ContainerName 2>$null
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPreference
    }
    return ($exitCode -eq 0 -and $state -eq "true")
}

# 지정한 Docker 컨테이너 존재 여부(중지 상태 포함) 확인
function Test-ContainerExists {
    param([string]$ContainerName)
    $prevPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $found = docker ps -a --filter "name=^/$ContainerName$" --format "{{.Names}}"
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPreference
    }
    return ($exitCode -eq 0 -and $found -eq $ContainerName)
}

# 대상 URL /health 응답의 HTTP 200, UP 상태 및 슬롯 일치 여부 검증
function Test-SlotHealth {
    param(
        [string]$Url,
        [string]$ExpectedSlot
    )
    try {
        $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3
        if ($response.StatusCode -ne 200) {
            return $false
        }
        $payload = $response.Content | ConvertFrom-Json
        return ($payload.status -eq "UP" -and $payload.slot -eq $ExpectedSlot)
    } catch {
        return $false
    }
}

# 복구 대상 슬롯의 기동 유지 및 /health 통과 대기
function Wait-SlotHealthy {
    param(
        [string]$ContainerName,
        [int]$Port,
        [string]$ExpectedSlot,
        [int]$Retries,
        [int]$IntervalSec
    )

    $healthUrl = "http://127.0.0.1:$Port/health"
    for ($attempt = 1; $attempt -le $Retries; $attempt++) {
        if (-not (Test-ContainerRunning $ContainerName)) {
            Write-Host "[$attempt/$Retries] $ContainerName 컨테이너 미실행 상태 감지" -ForegroundColor Red
            return $false
        }
        if (Test-SlotHealth -Url $healthUrl -ExpectedSlot $ExpectedSlot) {
            Write-Host "[$attempt/$Retries] $healthUrl 복구 슬롯 헬스체크 통과 ($ExpectedSlot)" -ForegroundColor Green
            return $true
        }
        Write-Host "[$attempt/$Retries] $healthUrl 복구 슬롯 헬스체크 대기 중..."
        if ($attempt -lt $Retries) {
            Start-Sleep -Seconds $IntervalSec
        }
    }
    return $false
}

# 장애 슬롯 컨테이너 중지 및 옵션에 따른 컨테이너 제거 수행
function Stop-FailedSlot {
    param(
        [string]$DockerDir,
        [string]$FailedSlotName,
        [bool]$ShouldRemove
    )
    if (-not $FailedSlotName) {
        return
    }

    $failedService = "app-$FailedSlotName"
    $failedContainer = "reservation-app-$FailedSlotName"

    Push-Location $DockerDir
    try {
        $prevPreference = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        if (Test-ContainerExists $failedContainer) {
            docker compose stop $failedService
            if ($ShouldRemove) {
                docker compose rm -f $failedService
            }
        }
        $ErrorActionPreference = $prevPreference
    } finally {
        Pop-Location
    }
}

# 배포 경로 및 필수 Nginx 업스트림 파일 확인
$deployRoot = Split-Path -Parent $PSScriptRoot
$dockerDir = Join-Path $deployRoot "docker"
$nginxDir = Join-Path $deployRoot "nginx"
$upstreamFile = Join-Path $nginxDir "upstream.inc"

if (-not (Test-Path $upstreamFile)) {
    throw "필수 Nginx 업스트림 파일 미존재: $upstreamFile"
}

# auto 모드 시 현재 upstream.inc 활성 슬롯의 반대편 슬롯을 복구 대상으로 결정
if ($TargetSlot -eq "auto") {
    $currentUpstream = Get-Content $upstreamFile -Raw -Encoding UTF8
    if ($currentUpstream -match "app-blue:8080") {
        $currentSlot = "blue"
        $TargetSlot = "green"
    } elseif ($currentUpstream -match "app-green:8080") {
        $currentSlot = "green"
        $TargetSlot = "blue"
    } else {
        throw "현재 upstream.inc에서 활성 슬롯 판별 불가"
    }

    if (-not $FailedSlot) {
        $FailedSlot = $currentSlot
    }
}

Write-Host "=== Blue-Green 롤백 시작 ===" -ForegroundColor Yellow
Write-Host "복구 대상 슬롯: $TargetSlot | 정리 대상 슬롯: $FailedSlot | 장애 컨테이너 삭제: $RemoveFailed"

# 초기 배포 실패 시(기존 활성 슬롯 없음) 장애 컨테이너만 정리 후 종료
if ($TargetSlot -eq "none") {
    Stop-FailedSlot -DockerDir $dockerDir -FailedSlotName $FailedSlot -ShouldRemove ([bool]$RemoveFailed)
    Write-Host "롤백 완료 - 실패한 초기 배포 컨테이너 정리 완료" -ForegroundColor Cyan
    exit 0
}

$targetService = "app-$TargetSlot"
$targetContainer = "reservation-app-$TargetSlot"
$targetPort = if ($TargetSlot -eq "blue") { 8081 } else { 8082 }
$targetTemplate = Join-Path $nginxDir "upstream-$TargetSlot.inc"

if (-not (Test-Path $targetTemplate)) {
    throw "복구 대상 업스트림 템플릿 미존재: $targetTemplate"
}

# 복구 대상 슬롯 미실행 시 중지된 기존 컨테이너 우선 재기동(미존재 시 새로 생성)
if (-not (Test-ContainerRunning $targetContainer)) {
    Push-Location $dockerDir
    try {
        Invoke-CheckedCommand -Command { docker compose up -d --wait mysql } -ErrorMessage "MySQL 상태 확인 실패"
        if (Test-ContainerExists $targetContainer) {
            Write-Host "[1/3] 중지된 기존 슬롯($targetService) 재기동..."
            Invoke-CheckedCommand -Command { docker compose start $targetService } -ErrorMessage "기존 슬롯($targetService) 재기동 실패"
        } else {
            Write-Host "[1/3] 복구 대상 슬롯($targetService) 신규 기동..."
            Invoke-CheckedCommand -Command { docker compose up -d --no-deps $targetService } -ErrorMessage "복구 슬롯($targetService) 기동 실패"
        }
    } finally {
        Pop-Location
    }

    $restoredHealthy = Wait-SlotHealthy `
        -ContainerName $targetContainer `
        -Port $targetPort `
        -ExpectedSlot $TargetSlot `
        -Retries $MaxRetries `
        -IntervalSec $RetryIntervalSec
    if (-not $restoredHealthy) {
        throw "복구 대상 슬롯($TargetSlot) 헬스체크 실패로 롤백 중단"
    }
} else {
    Write-Host "[1/3] 복구 대상 슬롯($targetContainer) 실행 중 상태 확인"
}

# Nginx upstream.inc가 복구 대상 슬롯을 가리키지 않는 경우 전환 및 무중단 재적용
$currentUpstreamText = Get-Content $upstreamFile -Raw -Encoding UTF8
$switchedNginx = $false
if ($currentUpstreamText -notmatch "$targetService`:8080") {
    Write-Host "[2/3] Nginx upstream 전환 (-> $TargetSlot) 및 무중단 재적용..."
    Copy-Item -Path $targetTemplate -Destination $upstreamFile -Force
    $switchedNginx = $true

    if (-not (Test-ContainerRunning "reservation-nginx")) {
        Push-Location $dockerDir
        try {
            Invoke-CheckedCommand -Command { docker compose up -d nginx } -ErrorMessage "Nginx 기동 실패"
        } finally {
            Pop-Location
        }
    } else {
        Invoke-CheckedCommand -Command { docker exec reservation-nginx nginx -t } -ErrorMessage "롤백 후 Nginx 문법 검사 실패"
        Invoke-CheckedCommand -Command { docker exec reservation-nginx nginx -s reload } -ErrorMessage "롤백 후 Nginx reload 실패"
    }
} else {
    Write-Host "[2/3] Nginx upstream이 이미 복구 대상($TargetSlot)을 가리킴"
}

# Nginx 경유 복구 슬롯 정상 응답 확인 후 장애 슬롯 정리
Start-Sleep -Milliseconds 300
if (-not (Test-SlotHealth -Url "http://127.0.0.1/health" -ExpectedSlot $TargetSlot)) {
    throw "롤백 후 http://127.0.0.1/health 정상 응답 확인 실패"
}

if ($FailedSlot -and $FailedSlot -ne $TargetSlot) {
    if ($switchedNginx) {
        Start-Sleep -Seconds 2
    }
    Write-Host "[3/3] 장애 슬롯($FailedSlot) 정리..."
    Stop-FailedSlot -DockerDir $dockerDir -FailedSlotName $FailedSlot -ShouldRemove ([bool]$RemoveFailed)
} else {
    Write-Host "[3/3] 추가 정리 대상 슬롯 없음"
}

# 최종 복구 상태 출력
$finalCheck = Invoke-WebRequest -Uri "http://127.0.0.1/health" -UseBasicParsing -TimeoutSec 3
Write-Host "=== Blue-Green 롤백 완료 ===" -ForegroundColor Cyan
Write-Host "활성 슬롯: $TargetSlot | 응답: HTTP $($finalCheck.StatusCode) $($finalCheck.Content)"
