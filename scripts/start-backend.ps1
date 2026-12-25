$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root 'backend'
$jar = Join-Path $backend 'target\seat-guard-1.0.0.jar'
$logs = Join-Path $backend 'logs'

function Test-Backend {
    try {
        $r = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/health' -TimeoutSec 2
        return $r.status -eq 'UP'
    } catch { return $false }
}

if (Test-Backend) {
    Write-Host '座位管家后端已在运行：http://127.0.0.1:8080' -ForegroundColor Green
    exit 0
}
if (-not (Test-Path -LiteralPath $jar)) {
    Write-Host '找不到后端 jar，请先运行 Maven 打包。' -ForegroundColor Red
    exit 1
}
$mysql = Get-Service -Name 'MySQL80' -ErrorAction SilentlyContinue
if ($mysql -and $mysql.Status -ne 'Running') {
    Write-Host 'MySQL80 服务未运行，请先在“服务”中启动 MySQL80。' -ForegroundColor Red
    exit 1
}
New-Item -ItemType Directory -Path $logs -Force | Out-Null
$env:JAVA_HOME = 'D:\jdk-25.0.2'
$p = Start-Process -FilePath 'D:\jdk-25.0.2\bin\java.exe' -ArgumentList '-jar', "`"$jar`"" `
    -WorkingDirectory $backend -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput (Join-Path $logs 'backend-out.log') `
    -RedirectStandardError (Join-Path $logs 'backend-err.log')
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Milliseconds 500
    if (Test-Backend) {
        Write-Host "座位管家后端已启动（PID $($p.Id)）：http://127.0.0.1:8080" -ForegroundColor Green
        Write-Host '学生端请在微信开发者工具中打开 D:\HUAS LIBRARY\miniprogram（详情见 README.md）。'
        exit 0
    }
    if ($p.HasExited) { break }
}
Write-Host '后端启动失败，请查看 backend\logs\backend-out.log 与 backend-err.log。' -ForegroundColor Red
exit 1
