#!/usr/bin/env bash
set -euo pipefail

export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

DEPLOY_DIR="/opt/boutique-order-manager"
BACKUP_DIR="${DEPLOY_DIR}/backups"
RETENTION_DAYS=14
TIMESTAMP="$(date +%F_%H%M%S)"
TMP_FILE="${BACKUP_DIR}/boutique_db_${TIMESTAMP}.sql.gz.tmp"
FINAL_FILE="${BACKUP_DIR}/boutique_db_${TIMESTAMP}.sql.gz"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

cd "$DEPLOY_DIR"

echo "[$(date -Iseconds)] Starting MySQL backup..."

# Clean up partial temp file if the dump fails midway
trap 'rm -f "$TMP_FILE"' ERR

# --no-tablespaces avoids PROCESS privilege errors for non-root MySQL 8 users
docker compose exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" mysqldump -u"$MYSQL_USER" --single-transaction --routines --triggers --quick --no-tablespaces "$MYSQL_DATABASE"' \
  | gzip -9 > "$TMP_FILE"

# Verify archive integrity and non-empty output before finalizing
gzip -t "$TMP_FILE"
if [ ! -s "$TMP_FILE" ]; then
  echo "[$(date -Iseconds)] ERROR: Backup archive is empty." >&2
  rm -f "$TMP_FILE"
  exit 1
fi

mv "$TMP_FILE" "$FINAL_FILE"
chmod 600 "$FINAL_FILE"

FILE_SIZE="$(du -h "$FINAL_FILE" | cut -f1)"
echo "[$(date -Iseconds)] Backup saved: ${FINAL_FILE} (${FILE_SIZE})"

# Retention cleanup: remove backups older than RETENTION_DAYS
DELETED_COUNT="$(find "$BACKUP_DIR" -maxdepth 1 -type f -name "boutique_db_*.sql.gz" -mtime +"$RETENTION_DAYS" -print -delete | wc -l)"
echo "[$(date -Iseconds)] Cleanup complete: removed ${DELETED_COUNT} backup(s) older than ${RETENTION_DAYS} days."
