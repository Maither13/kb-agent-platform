$Root = Split-Path -Parent $PSScriptRoot
$PidFile = Join-Path $Root "data\pids.json"

if (Test-Path $PidFile) {
    $items = Get-Content $PidFile -Raw | ConvertFrom-Json
    foreach ($item in $items) {
        $p = Get-Process -Id $item.pid -ErrorAction SilentlyContinue
        if ($p) {
            & taskkill /PID $item.pid /T /F 2>$null | Out-Null
            Write-Host "已停止 $($item.name) (PID=$($item.pid))"
        } else {
            Write-Host "$($item.name) (PID=$($item.pid)) 已不在运行"
        }
    }
    Remove-Item $PidFile -Force -ErrorAction SilentlyContinue
} else {
    Write-Host "未发现运行记录 ($PidFile)，尝试按端口清理..."
}

# Fallback: ensure ports 8080-8084 are released even if started via java shim
foreach ($port in 8080, 8081, 8082, 8083, 8084) {
    $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        & taskkill /PID $c.OwningProcess /T /F 2>$null | Out-Null
        Write-Host "已释放端口 $port (PID=$($c.OwningProcess))"
    }
}
Write-Host "全部后台服务已清理。" -ForegroundColor Green
