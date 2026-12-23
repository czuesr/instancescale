# One-click InstanceScale: host .m2 install + optional Docker verify.
$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

if ($env:JAVA_HOME) { $env:Path = "$env:JAVA_HOME\bin;" + $env:Path }

Write-Host "==> host mvn install (with tests)"
mvn -B -Pall install
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "==> package template"
mvn -B -f instancescale-template/pom.xml clean test package
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

docker info 1>$null 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Docker not running — host install and template package done."
    Write-Host "Start Docker, then: docker compose --profile deps up -d"
    Write-Host "InstanceScale Framework UP (host .m2)"
    exit 0
}

Write-Host "==> docker deps (PostgreSQL, Redis, RocketMQ, MinIO)"
docker compose --profile deps up -d
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host "==> wait MinIO and RocketMQ init"
for ($i = 0; $i -lt 40; $i++) {
    $ready = $true
    foreach ($name in @("minio-init", "rocketmq-init")) {
        $initId = docker compose --profile deps ps -aq $name
        if (-not $initId) { $ready = $false; break }
        $status = docker inspect -f "{{.State.Status}} {{.State.ExitCode}}" $initId
        if ($status -notmatch "^exited 0") { $ready = $false; break }
    }
    if ($ready) { break }
    Start-Sleep -Seconds 3
}

Write-Host "InstanceScale Framework UP"
Write-Host "Start template: java -jar instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar"
