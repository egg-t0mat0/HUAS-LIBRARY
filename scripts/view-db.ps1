param(
    [string]$Query = ''
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $root '.env.local'
$mysql = 'D:\MYSQL\MySQL Server 8.0\bin\mysql.exe'

if (-not (Test-Path -LiteralPath $mysql)) {
    Write-Host "找不到 MySQL 客户端：$mysql" -ForegroundColor Red
    exit 1
}
if (-not (Test-Path -LiteralPath $envFile)) {
    Write-Host "找不到配置文件：$envFile" -ForegroundColor Red
    exit 1
}

$cfg = @{}
Get-Content -LiteralPath $envFile | ForEach-Object {
    $line = $_.Trim()
    if (-not $line -or $line.StartsWith('#')) { return }
    $i = $line.IndexOf('=')
    if ($i -gt 0) {
        $cfg[$line.Substring(0, $i).Trim()] = $line.Substring($i + 1).Trim().Trim('"').Trim("'")
    }
}
if (-not $cfg.ContainsKey('DB_HOST') -or -not $cfg.ContainsKey('DB_PASSWORD')) {
    Write-Host '.env.local 缺少数据库连接配置。' -ForegroundColor Red
    exit 1
}

$oldPassword = $env:MYSQL_PWD
$env:MYSQL_PWD = $cfg['DB_PASSWORD']
try {
    $args = @(
        "--host=$($cfg['DB_HOST'])",
        "--port=$($cfg['DB_PORT'])",
        "--user=$($cfg['DB_USER'])",
        "--database=$($cfg['DB_NAME'])",
        '--default-character-set=utf8mb4'
    )
    if ($Query) {
        & $mysql @args --table -e $Query
        exit $LASTEXITCODE
    }
    Write-Host '已连接到本地演示数据库（只建议查询，不要直接修改业务数据）。' -ForegroundColor Green
    Write-Host "数据库：$($cfg['DB_NAME'])    主机：$($cfg['DB_HOST']):$($cfg['DB_PORT'])"
    Write-Host '常用命令：'
    Write-Host '  SHOW TABLES;'
    Write-Host '  SELECT id, username, name, role, credit_score FROM users;'
    Write-Host '  SELECT id, seat_code, status, start_time, end_time, checkin_at FROM reservations ORDER BY id DESC LIMIT 10;'
    Write-Host '  SELECT id, user_id, delta, balance_after, reason, created_at FROM credit_records ORDER BY id DESC LIMIT 20;'
    Write-Host '  SELECT id, user_id, status, reason, created_at FROM credit_appeals ORDER BY id DESC;'
    Write-Host '  exit;  （退出 MySQL，回到命令行）'
    Write-Host ''
    & $mysql @args
    exit $LASTEXITCODE
}
finally {
    if ($null -eq $oldPassword) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue }
    else { $env:MYSQL_PWD = $oldPassword }
}
