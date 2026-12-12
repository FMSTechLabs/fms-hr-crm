#!/bin/sh
# Start the CRM from the merged feature/ai-calling-centre checkout. Logs: /private/tmp/fms-hr-crm-logs
cd /Users/vinaykumar/IdeaProjects/Vinay/work/projects/fms-hr-crm || exit 1
L=/private/tmp/fms-hr-crm-logs; mkdir -p $L
nohup java -jar hr-service-registry/target/hr-service-registry-0.0.1-SNAPSHOT.jar --spring.profiles.active=local > $L/registry.log 2>&1 &
sleep 6
for s in gateway auth-service platform-service lead-service; do
  nohup java -jar hr-$s/target/hr-$s-0.0.1-SNAPSHOT.jar --spring.profiles.active=local > $L/$s.log 2>&1 &
done
VOICE_SANDBOX_WEBHOOK_SECRET=dev-sandbox-secret nohup java -jar hr-tenant-service/target/hr-tenant-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local > $L/tenant-service.log 2>&1 &
cd hr-frontend && nohup ./node_modules/.bin/vite --host 127.0.0.1 > $L/frontend.log 2>&1 &
echo started
