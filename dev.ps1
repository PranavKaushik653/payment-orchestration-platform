# Starts Postgres + Redis + Kafka, then the Spring Boot backend (demo profile) and the Vite UI in two windows.
# Usage (PowerShell, from the repo root):  .\dev.ps1
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

Write-Host '==> Starting infrastructure (docker compose)...'
docker compose up -d --wait
if ($LASTEXITCODE -ne 0) { throw 'docker compose failed - is Docker Desktop running?' }

Write-Host '==> Starting backend on http://localhost:8085 (demo profile: local-only demo login) ...'
Start-Process powershell -ArgumentList '-NoExit', '-Command', "Set-Location '$root'; `$env:SPRING_PROFILES_ACTIVE='demo'; .\mvnw.cmd spring-boot:run"

Write-Host '==> Starting UI on http://localhost:5173 ...'
Start-Process powershell -ArgumentList '-NoExit', '-Command', "Set-Location '$root\ui'; if (-not (Test-Path node_modules)) { npm install }; npm run dev"

Write-Host ''
Write-Host 'Open http://localhost:5173 once the backend log shows "Started PaymentOrchestrationApplication".'
Write-Host 'Sign in with the local demo account (demo / demo-pass-1234) or create your own account.'
Write-Host 'Stop: close the two windows, then run: docker compose down'
