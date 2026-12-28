# 작성자: 최용건
# 작성일: 2026-12-15
# 설명: Docker Compose 및 Nginx 기반 Blue-Green 무중단 자동 배포 및 장애 시 rollback-bg.ps1 연동 스크립트

param(
    # 배포할 애플리케이션 버전 태그 지정
    [string]$Version = "v1",
    # 의도적 헬스체크 장애 버전(503) 시뮬레이션 스위치
    [switch]$SimulateFailure,
    # Docker 이미지 빌드 생략 스위치
    [switch]$SkipBuild,
    # 신규 슬롯 헬스체크 최대 재시도 횟수 지정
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

# 지정한 Docker 컨테이너의 현재 실행 상태(true/false) 조회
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

# Nginx upstream.inc와 컨테이너 실행 상태를 함께 확인해 현재 활성 슬롯 판별
function Get-RunningSlot {
    param([string]$UpstreamFile)

    if (Test-Path $UpstreamFile) {
        $content = Get-Content $UpstreamFile -Raw -Encoding UTF8
        if ($content -match "app-blue:8080" -and (Test-ContainerRunning "reservation-app-blue")) {
            return "blue"
        }
        if ($content -match "app-green:8080" -and (Test-ContainerRunning "reservation-app-green")) {
            return "green"
        }
    }

    if (Test-ContainerRunning "reservation-app-blue") {
        return "blue"
    }
    if (Test-ContainerRunning "reservation-app-green") {
        return "green"
    }
    return "none"
}

# 대상 URL /health 응답의 HTTP 200, UP 상태, 슬롯 및 버전 일치 여부 검증
function Test-EndpointHealth {
    param(
        [string]$Url,
        [string]$ExpectedSlot,
        [string]$ExpectedVersion
    )
    try {
        $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3
        if ($response.StatusCode -ne 200) {
            return $false
        }
        $payload = $response.Content | ConvertFrom-Json
        return (
            $payload.status -eq "UP" -and
            $payload.slot -eq $ExpectedSlot -and
            $payload.version -eq $ExpectedVersion
        )
    } catch {
        return $false
    }
}

# 신규 슬롯 컨테이너 기동 유지 및 /health 엔드포인트 통과까지 주기적 대기
function Wait-SlotHealthy {
    param(
        [string]$ContainerName,
        [int]$Port,
        [string]$ExpectedSlot,
        [string]$ExpectedVersion,
        [int]$Retries,
        [int]$IntervalSec
    )

    $healthUrl = "http://127.0.0.1:$Port/health"
    for ($attempt = 1; $attempt -le $Retries; $attempt++) {
        # 컨테이너 비정상 종료 시 추가 대기 없이 즉시 실패 처리
        if (-not (Test-ContainerRunning $ContainerName)) {
            Write-Host "[$attempt/$Retries] $ContainerName 컨테이너 미실행 상태 감지" -ForegroundColor Red
            return $false
        }

        if (Test-EndpointHealth -Url $healthUrl -ExpectedSlot $ExpectedSlot -ExpectedVersion $ExpectedVersion) {
            Write-Host "[$attempt/$Retries] $healthUrl 헬스체크 통과 ($ExpectedSlot / $ExpectedVersion)" -ForegroundColor Green
            return $true
        }

        Write-Host "[$attempt/$Retries] $healthUrl 헬스체크 대기 중..."
        if ($attempt -lt $Retries) {
            Start-Sleep -Seconds $IntervalSec
        }
    }
    return $false
}

# 배포 경로 및 필수 파일(.env, upstream.inc, rollback-bg.ps1) 존재 여부 확인
$deployRoot = Split-Path -Parent $PSScriptRoot
$dockerDir = Join-Path $deployRoot "docker"
$nginxDir = Join-Path $deployRoot "nginx"
$envFile = Join-Path $dockerDir ".env"
$upstreamFile = Join-Path $nginxDir "upstream.inc"
$rollbackScript = Join-Path $PSScriptRoot "rollback-bg.ps1"

if (-not (Test-Path $envFile)) {
    throw "필수 환경 변수 파일 미존재: $envFile"
}
if (-not (Test-Path $upstreamFile)) {
    throw "필수 Nginx 업스트림 파일 미존재: $upstreamFile"
}
if (-not (Test-Path $rollbackScript)) {
    throw "필수 롤백 스크립트 미존재: $rollbackScript"
}

# 현재 활성 슬롯 감지 및 다음 배포 대상(대기 슬롯) 결정
$activeSlot = Get-RunningSlot -UpstreamFile $upstreamFile
if ($activeSlot -eq "blue") {
    $targetSlot = "green"
    $targetService = "app-green"
    $targetContainer = "reservation-app-green"
    $targetPort = 8082
    $activeService = "app-blue"
} else {
    $targetSlot = "blue"
    $targetService = "app-blue"
    $targetContainer = "reservation-app-blue"
    $targetPort = 8081
    $activeService = if ($activeSlot -eq "green") { "app-green" } else { "" }
}

$targetTemplate = Join-Path $nginxDir "upstream-$targetSlot.inc"
if (-not (Test-Path $targetTemplate)) {
    throw "대상 슬롯 업스트림 템플릿 미존재: $targetTemplate"
}

$healthyFlag = if ($SimulateFailure) { "false" } else { "true" }
Write-Host "=== Blue-Green 자동 배포 시작 ===" -ForegroundColor Cyan
Write-Host "현재 활성 슬롯: $activeSlot | 배포 대상 슬롯: $targetSlot | 버전: $Version | 장애 시뮬레이션: $SimulateFailure"

# 대상 슬롯 버전 및 헬스 상태 시뮬레이션 환경 변수 설정
if ($targetSlot -eq "blue") {
    $env:BLUE_VERSION = $Version
    $env:BLUE_HEALTHY = $healthyFlag
} else {
    $env:GREEN_VERSION = $Version
    $env:GREEN_HEALTHY = $healthyFlag
}

Push-Location $dockerDir
try {
    # 공유 MySQL 컨테이너 기동 및 healthy 상태 대기
    Write-Host "[1/5] MySQL 상태 확인 및 기동..."
    Invoke-CheckedCommand -Command { docker compose up -d --wait mysql } -ErrorMessage "MySQL 기동 실패"

    # 대상 슬롯 이미지 빌드(SkipBuild 지정 시 생략)
    if (-not $SkipBuild) {
        Write-Host "[2/5] $targetService ($Version) 이미지 빌드..."
        Invoke-CheckedCommand -Command { docker compose build $targetService } -ErrorMessage "$targetService 이미지 빌드 실패"
    } else {
        Write-Host "[2/5] -SkipBuild 옵션으로 이미지 빌드 생략"
    }

    # 기존 활성 슬롯에 영향 없이 대기 슬롯 컨테이너만 기동
    Write-Host "[3/5] $targetService 컨테이너 기동 (포트 $targetPort -> 8080)..."
    Invoke-CheckedCommand -Command { docker compose up -d --no-deps --force-recreate $targetService } -ErrorMessage "$targetService 컨테이너 기동 실패"
} finally {
    Pop-Location
}

# 신규 슬롯 직접 헬스체크 수행 및 실패 시 rollback-bg.ps1 호출
Write-Host "[4/5] 신규 슬롯($targetSlot) 헬스체크 검증..."
$isHealthy = Wait-SlotHealthy `
    -ContainerName $targetContainer `
    -Port $targetPort `
    -ExpectedSlot $targetSlot `
    -ExpectedVersion $Version `
    -Retries $MaxRetries `
    -IntervalSec $RetryIntervalSec

if (-not $isHealthy) {
    Write-Host "신규 슬롯 헬스체크 실패 감지 -> rollback-bg.ps1 자동 롤백 실행" -ForegroundColor Yellow
    & $rollbackScript -TargetSlot $activeSlot -FailedSlot $targetSlot -RemoveFailed
    exit 1
}

# 헬스체크 통과 시에만 Nginx upstream 교체 및 무중단 설정 재적용
Write-Host "[5/5] Nginx upstream 전환 ($activeSlot -> $targetSlot) 및 트래픽 검증..."
try {
    Copy-Item -Path $targetTemplate -Destination $upstreamFile -Force

    if (-not (Test-ContainerRunning "reservation-nginx")) {
        Push-Location $dockerDir
        try {
            Invoke-CheckedCommand -Command { docker compose up -d nginx } -ErrorMessage "Nginx 기동 실패"
        } finally {
            Pop-Location
        }
    } else {
        Invoke-CheckedCommand -Command { docker exec reservation-nginx nginx -t } -ErrorMessage "Nginx 설정 문법 검사 실패"
        Invoke-CheckedCommand -Command { docker exec reservation-nginx nginx -s reload } -ErrorMessage "Nginx reload 실패"
    }

    # 전환 직후 Nginx 엔드포인트(80 포트) 경유 신규 슬롯 응답 확인
    Start-Sleep -Milliseconds 300
    if (-not (Test-EndpointHealth -Url "http://127.0.0.1/health" -ExpectedSlot $targetSlot -ExpectedVersion $Version)) {
        throw "Nginx 전환 후 http://127.0.0.1/health 응답 검증 실패"
    }
} catch {
    Write-Host "트래픽 전환 중 오류 발생 ($($_.Exception.Message)) -> rollback-bg.ps1 자동 롤백 실행" -ForegroundColor Red
    & $rollbackScript -TargetSlot $activeSlot -FailedSlot $targetSlot -RemoveFailed
    exit 1
}

# 기존 활성 슬롯 graceful drain 대기 후 구버전 컨테이너 중지
if ($activeService) {
    Start-Sleep -Seconds 2
    Push-Location $dockerDir
    try {
        Invoke-CheckedCommand -Command { docker compose stop $activeService } -ErrorMessage "구버전 슬롯($activeService) 중지 실패"
    } finally {
        Pop-Location
    }

    # 구버전 중지 후에도 Nginx 서비스 정상 응답 최종 확인
    if (-not (Test-EndpointHealth -Url "http://127.0.0.1/health" -ExpectedSlot $targetSlot -ExpectedVersion $Version)) {
        throw "구버전 슬롯 중지 후 서비스 응답 확인 실패"
    }
}

Write-Host "=== Blue-Green 무중단 배포 완료 ===" -ForegroundColor Green
Write-Host "이전 슬롯: $activeSlot | 신규 활성 슬롯: $targetSlot | 버전: $Version"
