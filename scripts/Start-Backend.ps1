param([switch]$UseExistingDatabase)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot

$port = if ($env:SERVER_PORT) { [int]$env:SERVER_PORT } elseif ($env:APP_PORT) { [int]$env:APP_PORT } else { 8085 }
$address = if ($env:SERVER_ADDRESS) { $env:SERVER_ADDRESS } elseif ($env:APP_HOST) { $env:APP_HOST } else { '127.0.0.1' }
$wildcardAddresses = @('0.0.0.0', '::')
$listener = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() |
    Where-Object {
        $_.Port -eq $port -and
        ($_.Address.ToString() -eq $address -or $_.Address.ToString() -in $wildcardAddresses -or $address -in $wildcardAddresses)
    } | Select-Object -First 1
if ($listener) {
    throw "后端端口 ${port} 已被占用。如果后端已启动，可直接使用。若要重启，请先在原启动终端按 Ctrl+C。"
}

if (-not $UseExistingDatabase) {
    . (Join-Path $PSScriptRoot 'LocalDatabase.ps1')
    $env:DB_NAME = 'study_room'
    $env:STUDYROOM_DEMO = 'true'
}

Push-Location (Join-Path $project 'backend')
try {
    $repository = Join-Path (Get-Location).Path '.mvn\repository'
    & .\mvnw.cmd "-Dmaven.repo.local=$repository" -B -ntp -DskipTests spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw '后端启动或运行失败。' }
} finally {
    Pop-Location
}
