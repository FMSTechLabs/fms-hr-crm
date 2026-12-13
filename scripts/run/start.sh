#!/bin/sh
# Start the HR CRM app (one Spring Boot jar, port 8080) plus the Vite dev server for one environment.
#   sh scripts/run/start.sh local     # Neon dev branch, values from .env.local
#   sh scripts/run/start.sh preprod   # values from .env.preprod
#   sh scripts/run/start.sh prod      # values from .env.prod (frontend not started)
#   sh scripts/run/start.sh h2        # in-memory H2, no env file needed (data lost on restart)
# Build first: sh ./mvnw clean package -DskipTests
# Logs: /private/tmp/fms-hr-crm-logs/<env>/app.log and frontend.log
ENV_NAME=${1:-local}
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
cd "$ROOT" || exit 1

case "$ENV_NAME" in
  local|preprod|prod|h2) ;;
  *) echo "Unknown environment '$ENV_NAME' (use local, preprod, prod or h2)"; exit 1 ;;
esac

if [ "$ENV_NAME" != h2 ]; then
  ENV_FILE="$ROOT/.env.$ENV_NAME"
  if [ ! -f "$ENV_FILE" ]; then
    echo "Missing $ENV_FILE. Copy .env.$ENV_NAME.example to .env.$ENV_NAME and fill it in."
    exit 1
  fi
  set -a; . "$ENV_FILE"; set +a
  for v in DB_URL DB_USER DB_PASS; do
    eval "val=\${$v}"
    [ -n "$val" ] || { echo "$v is empty in $ENV_FILE"; exit 1; }
  done
fi
export SPRING_PROFILES_ACTIVE=$ENV_NAME
[ "$ENV_NAME" = h2 ] && export VOICE_SANDBOX_WEBHOOK_SECRET=${VOICE_SANDBOX_WEBHOOK_SECRET:-dev-sandbox-secret}
[ "$ENV_NAME" = local ] && export VOICE_SANDBOX_WEBHOOK_SECRET=${VOICE_SANDBOX_WEBHOOK_SECRET:-dev-sandbox-secret}

L=/private/tmp/fms-hr-crm-logs/$ENV_NAME; mkdir -p "$L"
JAR="$ROOT/app/target/hr-crm.jar"
[ -f "$JAR" ] || { echo "Missing $JAR. Build first: sh ./mvnw clean package -DskipTests"; exit 1; }
nohup java -jar "$JAR" > "$L/app.log" 2>&1 &
echo "App starting on http://localhost:${PORT:-8080} (pid $!)"

if [ "$ENV_NAME" != prod ]; then
  MODE=development; [ "$ENV_NAME" = preprod ] && MODE=preprod
  (cd hr-frontend && nohup ./node_modules/.bin/vite --mode "$MODE" --host 127.0.0.1 > "$L/frontend.log" 2>&1 &)
fi
echo "Started $ENV_NAME (profile $SPRING_PROFILES_ACTIVE). Logs in $L"
