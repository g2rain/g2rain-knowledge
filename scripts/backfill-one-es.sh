#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 2 || $# -gt 3 || ! "$1" =~ ^https?://[^[:space:]]+$ || ! "$2" =~ ^[1-9][0-9]*$ || "${3:-dry-run}" != dry-run && "${3:-dry-run}" != --apply ]]; then
  echo "Usage: bash scripts/backfill-one-es.sh <gateway-service-base-url> <revision-id> [--apply]" >&2
  exit 2
fi

base_url="${1%/}"
revision_id="$2"
mode="${3:-dry-run}"
for dependency in curl python3; do
  command -v "$dependency" >/dev/null || { echo "Missing dependency: $dependency" >&2; exit 2; }
done

if [[ -z "${KNOWLEDGE_TOKEN:-}" ]]; then
  read -r -s -p "Gateway administrator bearer token: " KNOWLEDGE_TOKEN
  printf '\n' >&2
fi
if [[ ! "$KNOWLEDGE_TOKEN" =~ ^[A-Za-z0-9._~+/=-]+$ ]]; then
  echo 'Invalid bearer token' >&2
  exit 2
fi

call_backfill() {
  local dry_run="$1" expected_status="$2" response
  response=$(printf 'header = "Authorization: Bearer %s"\n' "$KNOWLEDGE_TOKEN" |
    curl --config - --silent --show-error --fail --connect-timeout 10 --max-time "${BACKFILL_TIMEOUT_SECONDS:-600}" \
      --request POST "$base_url/knowledge_ops/index/backfill?revisionId=$revision_id&dryRun=$dry_run")
  printf '%s\n' "$response" | python3 -c '
import json
import sys

try:
    body = json.load(sys.stdin)
    data = body.get("data") or {}
    entries = data.get("entries") or []
    ok = (
        body.get("status") == 200
        and data.get("dryRun") is (sys.argv[1] == "true")
        and len(entries) == 1
        and str(entries[0].get("revisionId")) == sys.argv[2]
        and entries[0].get("status") == sys.argv[3]
    )
    print(json.dumps({"status": body.get("status"), "entries": entries}, ensure_ascii=False, indent=2))
except (ValueError, TypeError, AttributeError) as error:
    print("Unexpected response from the backfill API", file=sys.stderr)
    sys.exit(1)
if not ok:
    sys.exit("Backfill did not return the expected result")
' "$dry_run" "$revision_id" "$expected_status"
}

call_backfill true READY
if [[ "$mode" == --apply ]]; then
  call_backfill false INDEXED
else
  echo 'Dry run passed. Re-run with --apply to index this revision.'
fi
