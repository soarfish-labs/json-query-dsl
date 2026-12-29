#!/usr/bin/env bash
set -euo pipefail

log=$(mktemp)
trap 'rm -f "$log"' EXIT

# Retry only a rate-limited dependency download, never a failing test or deployment.
options=(--batch-mode --no-transfer-progress)
for delay in 30 60 0; do
    if mvn "${options[@]}" "$@" 2>&1 | tee "$log"; then
        exit 0
    fi
    if [[ $delay == 0 ]] || ! grep -Eiq '\[ERROR\].*transfer (artifact|metadata).*(status code[ :]*429\b|429 Too Many Requests)' "$log"; then
        exit 1
    fi
    echo "Maven repository returned HTTP 429. Retrying in ${delay}s."
    sleep "$delay"
    options=(--batch-mode --no-transfer-progress --update-snapshots)
done
