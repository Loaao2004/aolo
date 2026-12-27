#!/bin/bash
set -euo pipefail

DB="${MYSQL_DATABASE:-aolo}"
SQL_DIR="/sql"
SCRIPTS=(
  "aolo_v1_schema.sql"
  "v2_payment.sql"
  "v2_after_sale.sql"
  "v2_coupon.sql"
  "v2_review.sql"
  "v2_banner.sql"
  "v2_seckill.sql"
  "v2_rbac.sql"
  "v2_governance.sql"
  "v2_freight.sql"
  "v2_dashboard_export.sql"
  "v2_fund.sql"
  "v3_sla_config.sql"
  "v4_notify_domain.sql"
  "v6_ops_monitor.sql"
  "v7_agent.sql"
  "v8_agent_rag_mcp.sql"
  "v9_agent_console.sql"
  "v10_agent_improvements.sql"
  "v11_agent_feedback_reason.sql"
  "v12_agent_conversation_summary.sql"
  "v13_agent_human_service.sql"
)

for file in "${SCRIPTS[@]}"; do
  echo "[aolo-init] applying ${file}"
  MYSQL_PWD="${MYSQL_ROOT_PASSWORD}" mysql --protocol=socket --default-character-set=utf8mb4 -uroot "${DB}" < "${SQL_DIR}/${file}"
done

echo "[aolo-init] schema done"
