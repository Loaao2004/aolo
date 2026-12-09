#!/bin/sh
set -e

mkdir -p /app/uploads
if [ -d /opt/demo-uploads ]; then
  cp -rn /opt/demo-uploads/. /app/uploads/ 2>/dev/null || true
fi

exec "$@"
