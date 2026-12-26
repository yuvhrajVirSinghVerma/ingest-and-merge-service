#!/usr/bin/env bash
# Loads every supplied file. Safe to run again: the second run adds nothing.
# Usage: API_KEY=<key> scripts/load-sample-data.sh [base URL]
set -euo pipefail

: "${API_KEY:?Set API_KEY to your tenant key}"
base="${1:-http://localhost:8080}"
data="$(cd "$(dirname "$0")/../sample-data" && pwd)"

send() {
  printf '%-20s ' "$(basename "$2")"
  curl --silent --show-error --fail-with-body \
    -H "X-API-Key: ${API_KEY}" -H 'Content-Type: application/json' \
    --data-binary "@$2" "${base}$1"
  echo
}

for file in "$data"/members_page_*.json; do
  send /v1/ingest/members "$file"
done
send /v1/ingest/claims "$data/recent_claims.json"
