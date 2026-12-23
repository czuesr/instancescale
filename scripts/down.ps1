$ErrorActionPreference = "Stop"
Set-Location (Split-Path -Parent $PSScriptRoot)
docker compose --profile verify --profile deps --profile observe --profile install down
Write-Host "Framework compose stopped. Wipe Postgres volume: docker compose --profile deps down -v"
