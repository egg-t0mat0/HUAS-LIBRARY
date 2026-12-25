$ErrorActionPreference = 'Continue'
$conn = Get-NetTCPConnection -State Listen -LocalPort 8080 -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $conn) {
    Write-Host '8080 端口没有在运行的后端。'
    exit 0
}
$p = Get-CimInstance Win32_Process -Filter "ProcessId=$($conn.OwningProcess)" -ErrorAction SilentlyContinue
if ($p -and $p.CommandLine -match 'seat-guard-1\.0\.0\.jar') {
    Stop-Process -Id $conn.OwningProcess -Force
    Write-Host "已停止座位管家后端（PID $($conn.OwningProcess)）。MySQL80 服务保持不变。"
    exit 0
}
Write-Host '8080 端口被其他程序占用，未停止。'
exit 1
