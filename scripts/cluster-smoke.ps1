# Nacos 三节点集群 + 双模板实例：注册、配置、跨实例令牌、停掉一个节点后仍可发现。
$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

function Wait-Http($Url, $Name) {
    for ($i = 0; $i -lt 40; $i++) {
        try {
            $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3
            if ($response.StatusCode -ge 200 -and $response.StatusCode -lt 300) { return }
        } catch { }
        Start-Sleep -Seconds 3
    }
    throw "timeout waiting for $Name"
}

function Wait-Nacos($Port, $Name) {
    $url = "http://127.0.0.1:$Port/nacos/v3/admin/core/state/readiness"
    for ($i = 0; $i -lt 80; $i++) {
        try {
            $response = Invoke-RestMethod -Uri $url -TimeoutSec 3
            if ($response.code -eq 0 -and $response.data -eq "ok") { return }
        } catch { }
        Start-Sleep -Seconds 3
    }
    throw "timeout waiting for $Name"
}

function Get-RegisteredHosts {
    $instances = Invoke-RestMethod "http://127.0.0.1:8848/nacos/v3/admin/ns/instance/list?serviceName=instancescale-template&groupName=DEFAULT_GROUP&namespaceId=public"
    return @($instances.data)
}

docker compose --profile deps --profile nacos up -d
if ($LASTEXITCODE -ne 0) { throw "compose up failed" }

Wait-Nacos 8848 "nacos1"
Wait-Nacos 8858 "nacos2"
Wait-Nacos 8868 "nacos3"

$servers = Invoke-RestMethod "http://127.0.0.1:8848/nacos/v3/admin/core/cluster/node/list"
$upNodes = @($servers.data | Where-Object { $_.state -eq "UP" })
if ($upNodes.Count -lt 3) { throw "nacos cluster members=$($upNodes.Count)" }

$configBody = @{
    dataId = "instancescale-template.yaml"
    groupName = "DEFAULT_GROUP"
    namespaceId = "public"
    content = "instancescale:`n  template:`n    cluster-probe: nacos-ok`n"
    type = "yaml"
}
$published = Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:8848/nacos/v3/admin/cs/config" -Body $configBody
if (-not $published.data) { throw "nacos config publish failed" }

$jar = "instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar"
if (-not (Test-Path $jar)) { throw "template jar missing" }

$env:NACOS_SERVER_ADDR = "127.0.0.1:8848,127.0.0.1:8858,127.0.0.1:8868"
Remove-Item Env:INSTANCESCALE_WORKER_ID -ErrorAction SilentlyContinue
$p1 = Start-Process -FilePath "java" -ArgumentList @(
    "-jar", $jar,
    "--spring.profiles.active=nacos",
    "--server.port=8080",
    "--instancescale.template.self-url="
) -PassThru -WindowStyle Hidden -RedirectStandardOutput "$env:TEMP\instancescale-nacos-8080.log" -RedirectStandardError "$env:TEMP\instancescale-nacos-8080.err"
$env:INSTANCESCALE_WORKER_ID = "2"
$p2 = Start-Process -FilePath "java" -ArgumentList @(
    "-jar", $jar,
    "--spring.profiles.active=nacos",
    "--server.port=8081",
    "--instancescale.template.self-url="
) -PassThru -WindowStyle Hidden -RedirectStandardOutput "$env:TEMP\instancescale-nacos-8081.log" -RedirectStandardError "$env:TEMP\instancescale-nacos-8081.err"

try {
    Wait-Http "http://127.0.0.1:8080/actuator/health" "template-8080"
    Wait-Http "http://127.0.0.1:8081/actuator/health" "template-8081"

    $hosts = @()
    for ($i = 0; $i -lt 20; $i++) {
        $hosts = Get-RegisteredHosts
        if ($hosts.Count -ge 2) { break }
        Start-Sleep -Seconds 3
    }
    if ($hosts.Count -lt 2) { throw "nacos registered hosts=$($hosts.Count)" }

    $probe = Invoke-WebRequest "http://127.0.0.1:8080/actuator/info" -UseBasicParsing
    $probeText = if ($probe.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($probe.Content) } else { [string]$probe.Content }
    if ($probeText -notmatch "nacos-ok") { throw "nacos config was not loaded: $probeText" }

    $login = Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:8080/api/user/login" -ContentType "application/json" -Body '{"phone":"13800000001","password":"Demo@123456"}'
    $token = $login.data.token
    if (-not $token) { throw "login on 8080 failed" }
    $me = Invoke-RestMethod -Uri "http://127.0.0.1:8081/api/user/me" -Headers @{ Authorization = "Bearer $token" }
    if ($me.code -ne "OK") { throw "token from 8080 rejected by 8081" }

    docker compose --profile nacos stop nacos3
    Start-Sleep -Seconds 5
    $after = Get-RegisteredHosts
    if ($after.Count -lt 2) { throw "discovery failed after stopping one nacos node" }
    $meAgain = Invoke-RestMethod -Uri "http://127.0.0.1:8081/api/user/me" -Headers @{ Authorization = "Bearer $token" }
    if ($meAgain.code -ne "OK") { throw "cross-instance token failed after nacos node stop" }

    Write-Host "CLUSTER SMOKE OK hosts=$($after.Count)"
} finally {
    foreach ($proc in @($p1, $p2)) {
        if ($proc -and -not $proc.HasExited) {
            Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
        }
    }
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
        Where-Object { $_.CommandLine -match "instancescale-apiserver-1.0.0-SNAPSHOT.jar" } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    docker compose --profile nacos start nacos3 | Out-Null
    Wait-Nacos 8868 "nacos3-restart"
}
