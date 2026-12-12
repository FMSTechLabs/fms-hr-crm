#!/usr/bin/env python3
import json, time, urllib.request, urllib.error
# Re-creates the Demo Agency test tenant, users, a sample lead and a sandbox voice provider (in-memory H2 data is lost on restart).
# Usage: python3 scripts/local/seed-demo-data.py   (after scripts/local/start-local.sh)
G = "http://localhost:8080"

def call(method, path, body=None, token=None, ok=(200, 201, 204)):
    req = urllib.request.Request(G + path, method=method, data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Content-Type": "application/json", **({"Authorization": "Bearer " + token} if token else {})})
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            raw = r.read().decode()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"{method} {path} -> {e.code}: {e.read().decode()[:300]}")

def login(email, pw):
    return call("POST", "/auth/login", {"username": email, "password": pw})["accessToken"]

for i in range(120):
    try:
        login("owner@hrcrm.local", "Owner123!")
        call("GET", "/api/platform/tenants", token=login("owner@hrcrm.local", "Owner123!"))
        break
    except Exception as e:
        time.sleep(2)
else:
    raise SystemExit("services did not come up")

def tolerant(fn):
    # Lets the script be re-run after only hr-tenant-service was restarted (tenant and logins already exist).
    try:
        return fn()
    except RuntimeError as e:
        print("skipped:", str(e)[:120])

owner = login("owner@hrcrm.local", "Owner123!")
tolerant(lambda: call("POST", "/api/platform/tenants", {"name": "Demo Agency", "plan": "PROFESSIONAL", "adminEmail": "admin@demoagency.local",
     "adminFirstName": "Asha", "adminLastName": "Admin", "adminPassword": "Admin123!"}, owner))
time.sleep(2)
for _ in range(30):
    try:
        admin = login("admin@demoagency.local", "Admin123!"); break
    except Exception:
        time.sleep(2)
for first, last, email, pw, role in [("Ravi", "Agent", "agent@demoagency.local", "Agent123!", "AGENT"),
                                     ("Vani", "Viewer", "viewer@demoagency.local", "Viewer123!", "VIEWER")]:
    tolerant(lambda: call("POST", "/api/tenant/admin/users", {"firstName": first, "lastName": last, "email": email, "password": pw, "role": role}, admin))
agent = login("agent@demoagency.local", "Agent123!")
# Sandbox scenario = last digit of the phone (1 hot, 2 warm, 3 cold, 4 not interested, 5 callback, 6 no answer, 7 busy, 8 invalid, 9 failed)
for first, last, phone in [("Priya", "Sharma", "9876543210"), ("Rahul", "Verma", "9876543216"), ("Neha", "Gupta", "9876543212")]:
    call("POST", "/api/tenant/agent/leads", {"firstName": first, "lastName": last, "email": first.lower() + "@example.com",
         "phone": phone, "source": "Website", "status": "NEW"}, agent)
provider = call("POST", "/api/tenant/voice/providers", {"name": "Sandbox – Hinglish", "providerType": "MOCK",
     "webhookSecretRef": "VOICE_SANDBOX_WEBHOOK_SECRET", "enabled": True, "defaultConfig": True}, admin)
call("POST", "/api/tenant/voice/costs", {"providerConfigId": provider["id"], "effectiveFrom": time.strftime("%Y-%m-01"),
     "currency": "INR", "aiRatePerMinute": 6, "aiBillingIntervalSec": 60, "telephonyRatePerInterval": 0.5,
     "telephonyBillingIntervalSec": 60, "roundingMode": "UP", "taxPercent": 18}, admin)
viewer = login("viewer@demoagency.local", "Viewer123!")
print("users:", [u["email"] + "/" + u["role"] for u in call("GET", "/api/tenant/admin/users", token=admin)])
print("leads:", [l["firstName"] for l in call("GET", "/api/tenant/viewer/leads", token=viewer)])
print("voice providers:", [p["name"] for p in call("GET", "/api/tenant/voice/providers", token=admin)])
try:
    call("GET", "/api/tenant/voice/providers", token=agent); print("agent voice access: ALLOWED (unexpected)")
except RuntimeError as e:
    print("agent voice access:", str(e)[:60])
