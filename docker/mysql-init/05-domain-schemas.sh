#!/bin/bash
set -euo pipefail

DB="${MYSQL_DATABASE:-aolo}"
SQL_DIR="/sql"

echo "[aolo-init] applying v5_domain_schemas.sql (Phase 3.6 domain schemas)"
MYSQL_PWD="${MYSQL_ROOT_PASSWORD}" mysql --protocol=socket --default-character-set=utf8mb4 -uroot "${DB}" < "${SQL_DIR}/v5_domain_schemas.sql"

echo "[aolo-init] domain schemas done"
