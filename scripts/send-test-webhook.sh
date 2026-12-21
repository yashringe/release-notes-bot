#!/usr/bin/env bash
# Sends a signed "release published" webhook to a locally running bot.
# Usage: GITHUB_WEBHOOK_SECRET=change-me ./scripts/send-test-webhook.sh [payload.json] [url]
set -euo pipefail

payload_file="${1:-src/test/resources/fixtures/release-published.json}"
url="${2:-http://localhost:8080/webhooks/github}"
secret="${GITHUB_WEBHOOK_SECRET:?set GITHUB_WEBHOOK_SECRET}"

signature="sha256=$(openssl dgst -sha256 -hmac "$secret" "$payload_file" | awk '{print $NF}')"

curl -sS -i "$url" \
  -H "Content-Type: application/json" \
  -H "X-GitHub-Event: release" \
  -H "X-GitHub-Delivery: $(uuidgen 2>/dev/null || date +%s%N)" \
  -H "X-Hub-Signature-256: $signature" \
  --data-binary "@$payload_file"
echo
