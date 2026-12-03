#!/usr/bin/env bash
# Starts infra, backend (demo profile) and UI together. Usage (Git Bash / macOS / Linux, repo root):  ./dev.sh
# Ctrl+C stops the backend and UI; run `docker compose down` to stop the containers.
set -euo pipefail
cd "$(dirname "$0")"

echo "==> Starting infrastructure (docker compose)..."
docker compose up -d --wait

echo "==> Starting backend on http://localhost:8085 (demo profile: local-only demo login) ..."
SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run &
BACKEND_PID=$!

echo "==> Starting UI on http://localhost:5173 ..."
( cd ui && { [ -d node_modules ] || npm install; } && npm run dev ) &
UI_PID=$!

trap 'kill $BACKEND_PID $UI_PID 2>/dev/null || true' INT TERM EXIT
wait
