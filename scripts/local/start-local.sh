#!/bin/sh
# Kept for old habits: starts the "local" environment (Neon dev branch, .env.local).
# Without .env.local it falls back to the in-memory H2 setup.
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
if [ -f "$ROOT/.env.local" ]; then
  exec sh "$ROOT/scripts/run/start.sh" local
fi
echo "No .env.local found, starting with in-memory H2 (data is lost on restart)."
exec sh "$ROOT/scripts/run/start.sh" h2
