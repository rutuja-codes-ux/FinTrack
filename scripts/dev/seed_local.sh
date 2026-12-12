#!/usr/bin/env bash
# Local development helper to start a fresh guest session against a running local FinTrack API.
set -euo pipefail
API_BASE="${VITE_API_BASE_URL:-http://localhost:8080/api/v1}"
curl -sS -X POST "${API_BASE}/auth/guest?currency=INR" | head -c 500
echo ""
