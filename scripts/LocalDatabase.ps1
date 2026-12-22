param([switch]$Stop)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$local = Join-Path $project '.local'
$port = 3307
$mysql = (Get-Command mysql.exe -ErrorAction Stop).Source
$bin = Split-Path -Parent $mysql
$server = Join-Path $bin 'mysqld.exe'
$admin = Join-Path $bin 'mysqladmin.exe'
$appConfig = Join-Path $local 'db-password'
$initFile = Join-Path $local 'mysql-bootstrap.sql'
$logFile = Join-Path $local 'mysql.log'

New-Item -ItemType Directory -Force -Path $local | Out-Null
$aliasMarker = Join-Path $local 'mysql-path-id'
if (-not (Test-Path -LiteralPath $aliasMarker)) {
    [guid]::NewGuid().ToString('N') | Set-Content -Encoding ASCII -LiteralPath $aliasMarker
}
# MySQL for Windows can misread non-ASCII data paths during normal server startup.
$aliasPath = Join-Path $env:TEMP ('studyroom-mysql-' + (Get-Content -Raw -LiteralPath $aliasMarker).Trim())
if (-not (Test-Path -LiteralPath $aliasPath)) {
    New-Item -ItemType Junction -Path $aliasPath -Target $local | Out-Null
}
$data = Join-Path $aliasPath 'mysql-data'
$rootConfig = Join-Path $aliasPath 'mysql-root.ini'
$serverLog = Join-Path $aliasPath 'mysql.log'
$serverInit = Join-Path $aliasPath 'mysql-bootstrap.sql'

if ($Stop) {
    if (Test-Path -LiteralPath $rootConfig) {
        & $admin "--defaults-file=$rootConfig" shutdown
        if ($LASTEXITCODE -ne 0) { throw "无法停止端口 $port 的项目数据库。" }
    }
    return
}

if (-not (Test-Path -LiteralPath (Join-Path $data 'mysql'))) {
    $rootPassword = [guid]::NewGuid().ToString('N')
    $appPassword = [guid]::NewGuid().ToString('N')
    @"
[client]
host=127.0.0.1
port=$port
user=root
password=$rootPassword
"@ | Set-Content -Encoding ASCII -LiteralPath $rootConfig
    $appPassword | Set-Content -Encoding ASCII -LiteralPath $appConfig
    @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPassword';
CREATE DATABASE IF NOT EXISTS study_room CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS study_room_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'studyroom_dev'@'127.0.0.1' IDENTIFIED BY '$appPassword';
GRANT ALL PRIVILEGES ON study_room.* TO 'studyroom_dev'@'127.0.0.1';
GRANT ALL PRIVILEGES ON study_room_test.* TO 'studyroom_dev'@'127.0.0.1';
"@ | Set-Content -Encoding ASCII -LiteralPath $initFile
    & $server --no-defaults --initialize-insecure "--basedir=$(Split-Path -Parent $bin)" "--datadir=$data" "--log-error=$serverLog"
    if ($LASTEXITCODE -ne 0) { throw "MySQL 初始化失败。日志位于 $logFile" }
}

function Test-ProjectDatabase {
    $result = & $admin "--defaults-file=$rootConfig" --silent status 2>$null
    return $LASTEXITCODE -eq 0
}

if (-not (Test-ProjectDatabase)) {
    $arguments = @(
        '--no-defaults'
        ('--basedir="{0}"' -f (Split-Path -Parent $bin))
        ('--datadir="{0}"' -f $data)
        ('--log-error="{0}"' -f $serverLog)
        "--port=$port"
        '--bind-address=127.0.0.1'
        '--mysqlx=OFF'
        '--default-time-zone=+08:00'
    )
    if (Test-Path -LiteralPath $initFile) {
        $arguments += '--init-file="{0}"' -f $serverInit
    }
    $process = Start-Process -FilePath $server -ArgumentList $arguments -WindowStyle Hidden -PassThru
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        if (Test-ProjectDatabase) { break }
        if ($process.HasExited) { throw "MySQL 启动失败。日志位于 $logFile" }
        Start-Sleep -Milliseconds 500
    }
    if (-not (Test-ProjectDatabase)) { throw "MySQL 尚未就绪。日志位于 $logFile" }
}

if (Test-Path -LiteralPath $initFile) {
    Remove-Item -LiteralPath $initFile
}
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = "$port"
$env:DB_USER = 'studyroom_dev'
$env:DB_PASSWORD = (Get-Content -Raw -LiteralPath $appConfig).Trim()
Write-Host "项目 MySQL 已就绪 (127.0.0.1:$port)"
