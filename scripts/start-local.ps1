param(
    [ValidateSet("local", "mysql", "nacos")]
    [string]$Profile = "local",
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
$Backend = Join-Path $Root "backend"
$LogDir = Join-Path $Root "data\logs"
$PidFile = Join-Path $Root "data\pids.json"
$DbPath = Join-Path $Root "data\kb_platform"

New-Item -ItemType Directory -Force -Path $LogDir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $Root "data\uploads") | Out-Null

if (-not $SkipBuild) {
    Write-Host "[1/2] 打包后端微服务..." -ForegroundColor Cyan
    & mvn -B -f (Join-Path $Backend "pom.xml") -DskipTests package | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Maven 打包失败" }
}

$env:SPRING_PROFILES_ACTIVE = $Profile
$env:LOCAL_DB_PATH = ($DbPath -replace '\\', '/')
$env:UPLOAD_DIR = ((Join-Path $Root "data\uploads") -replace '\\', '/')

$services = @(
    @{ name = "system-service";   port = 8081 },
    @{ name = "biz-service";      port = 8082 },
    @{ name = "ai-agent-service"; port = 8083 },
    @{ name = "stats-service";    port = 8084 },
    @{ name = "api-gateway";      port = 8080 }
)

$JavaBin = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    Join-Path $env:JAVA_HOME "bin\java.exe"
} else {
    "java"
}

$pids = @()
Write-Host "[2/2] 以 profile=$Profile 启动 5 个微服务..." -ForegroundColor Cyan
foreach ($svc in $services) {
    $jar = Get-ChildItem (Join-Path $Backend "$($svc.name)\target") -Filter "$($svc.name)-*.jar" |
        Where-Object { $_.Name -notmatch 'sources|javadoc' } | Select-Object -First 1
    if (-not $jar) { throw "未找到 jar: $($svc.name)" }

    $outLog = Join-Path $LogDir "$($svc.name).out.log"
    $errLog = Join-Path $LogDir "$($svc.name).err.log"
    $proc = Start-Process -FilePath $JavaBin -ArgumentList "-Xms128m", "-Xmx384m", "-jar", "`"$($jar.FullName)`"" `
        -WorkingDirectory $Root -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru -WindowStyle Hidden
    $pids += @{ name = $svc.name; port = $svc.port; pid = $proc.Id }
    Write-Host "  -> $($svc.name) (port $($svc.port)) PID=$($proc.Id)"
    if ($svc.name -eq "system-service") {
        Write-Host "     等待 system-service 初始化数据库..."
        for ($i = 0; $i -lt 30; $i++) {
            Start-Sleep -Seconds 1
            try {
                $r = Invoke-WebRequest -Uri "http://127.0.0.1:8081/actuator/health" -UseBasicParsing -TimeoutSec 2
                if ($r.StatusCode -eq 200) { break }
            } catch {}
        }
    }
}

$pids | ConvertTo-Json | Set-Content -Path $PidFile -Encoding UTF8
Write-Host "`n所有服务已启动！日志目录: $LogDir" -ForegroundColor Green
Write-Host "停止命令: powershell -File .\scripts\stop-local.ps1"
