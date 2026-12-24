#!/usr/bin/env bash
set -euo pipefail
if [[ $# -lt 1 || $# -gt 2 || ! "$1" =~ ^https?://[^[:space:]\"\\]+$ || "${2:-dry-run}" != dry-run && "${2:-dry-run}" != --apply ]]; then
  echo "Usage: bash $0 <gateway-service-base-url> [--apply]" >&2
  exit 2
fi
base="${1%/}"
mode="${2:-dry-run}"
for tool in curl python3; do
  command -v "$tool" >/dev/null || { echo "Missing host dependency: $tool" >&2; exit 2; }
done
if [[ -z "${KNOWLEDGE_TOKEN:-}" ]]; then
  read -rsp 'Gateway administrator bearer token: ' KNOWLEDGE_TOKEN
  printf '\n' >&2
fi
[[ "$KNOWLEDGE_TOKEN" =~ ^[A-Za-z0-9._~+/=-]+$ ]] || { echo 'Invalid token' >&2; exit 2; }

scan() {
  local dry_run="$1" expected="$2" after=0 next response
  while :; do
    response=$(printf 'header = "Authorization: Bearer %s"\n' "$KNOWLEDGE_TOKEN" |
      curl --config - --silent --show-error --fail-with-body --connect-timeout 10 --max-time 600 \
        --request POST "$base/knowledge_ops/index/backfill?dryRun=$dry_run&afterId=$after&limit=5") || {
      printf '%s\n' "$response" >&2
      return 1
    }
    next=$(printf '%s\n' "$response" | python3 -c '
import json
import sys

body = json.load(sys.stdin)
if body.get("status") != 200:
    sys.exit(body.get("errorMessage") or "Backfill API failed")
page = body.get("data")
if not isinstance(page, dict) or page.get("dryRun") is not (sys.argv[1] == "true"):
    sys.exit("Unexpected backfill response")
entries = page["entries"]
if not entries and sys.argv[3] == "0":
    sys.exit("No active published revisions found for this institution")
for entry in entries:
    print(json.dumps(entry, ensure_ascii=False), file=sys.stderr)
if any(entry.get("status") != sys.argv[2] for entry in entries):
    sys.exit("Backfill stopped on an unsuccessful revision")
cursor = page.get("nextAfterId")
if cursor is not None:
    if int(cursor) <= int(sys.argv[3]):
        sys.exit("Invalid pagination cursor")
    print(int(cursor))
' "$dry_run" "$expected" "$after") || return 1
    [[ -n "$next" ]] || break
    after="$next"
  done
}

scan true READY
if [[ "$mode" == --apply ]]; then
  scan false INDEXED
  echo 'Backfill completed.'
else
  echo 'Dry run passed. Re-run with --apply to write Elasticsearch.'
fi
