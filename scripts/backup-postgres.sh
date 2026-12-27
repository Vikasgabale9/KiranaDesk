#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups}"
mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUTPUT="$BACKUP_DIR/kirana-${TIMESTAMP}.dump"

if ! docker compose -f compose.production.yaml ps --status running postgres >/dev/null 2>&1; then
  echo "PostgreSQL container is not running. Start the production stack first." >&2
  exit 1
fi

docker compose -f compose.production.yaml exec -T postgres sh -c \
  'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$OUTPUT"

if [[ ! -s "$OUTPUT" ]] || ! docker compose -f compose.production.yaml exec -T postgres pg_restore --list < "$OUTPUT" >/dev/null 2>&1; then
  rm -f "$OUTPUT"
  echo "Backup is empty or is not a readable PostgreSQL archive; backup failed." >&2
  exit 1
fi

chmod 600 "$OUTPUT"
sha256sum "$OUTPUT" > "$OUTPUT.sha256"
chmod 600 "$OUTPUT.sha256"
echo "Backup created: $OUTPUT"
echo "Checksum created: $OUTPUT.sha256"
echo "The local archive is not encrypted. Protect it and copy it to encrypted off-host storage. A local backup alone is not disaster recovery."
