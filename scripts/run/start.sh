#!/bin/sh
# Start every backend service plus the Vite dev server for one environment.
#   sh scripts/run/start.sh local     # Neon dev branch, values from .env.local
#   sh scripts/run/start.sh preprod   # values from .env.preprod
#   sh scripts/run/start.sh prod      # values from .env.prod (frontend not started)
#   sh scripts/run/start.sh h2        # in-memory H2, no env file needed (data lost on restart)
# Build first: sh ./mvnw clean package -DskipTests
# Logs: /private/tmp/fms-hr-crm-logs/<env>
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
nohup java -jar hr-service-registry/target/hr-service-registry-0.0.1-SNAPSHOT.jar > "$L/registry.log" 2>&1 &
sleep 6
for s in gateway auth-service platform-service tenant-service lead-service; do
  nohup java -jar hr-$s/target/hr-$s-0.0.1-SNAPSHOT.jar > "$L/$s.log" 2>&1 &
done

if [ "$ENV_NAME" != prod ]; then
  MODE=development; [ "$ENV_NAME" = preprod ] && MODE=preprod
  (cd hr-frontend && nohup ./node_modules/.bin/vite --mode "$MODE" --host 127.0.0.1 > "$L/frontend.log" 2>&1 &)
fi
echo "Started $ENV_NAME (profile $SPRING_PROFILES_ACTIVE). Logs in $L"
