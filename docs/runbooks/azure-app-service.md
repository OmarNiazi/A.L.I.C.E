# Runbook — Azure App Service (alice-api)

Operational procedures for the REST API host.

| Property | Value |
|---|---|
| App name | `alice-api` |
| Plan | B1 Basic (Linux) |
| Runtime | Java 21 — Java SE (embedded Tomcat in JAR) |
| Region | Southeast Asia |
| URL | `https://alice-api-ecd6fmexb3csacf5.southeastasia-01.azurewebsites.net` |
| Owner | Omar (Azure portal access) |
| CI/CD | GitHub Actions — `.github/workflows/main_alice-api.yml` |

---

## Deploying

### Automatic (normal path)

Push to `main`. GitHub Actions builds and deploys automatically. Takes ~3-5 minutes end-to-end.

Check progress: GitHub repo → **Actions** tab → latest workflow run.

### Manual redeploy (last known JAR)

Azure Portal → `alice-api` → **Deployment Center** → **Sync**.

### Manual deploy via GitHub Actions trigger

GitHub repo → **Actions** → `Build and deploy JAR app to Azure Web App - alice-api` → **Run workflow** → `main`.

---

## Checking the API is alive

```
GET https://alice-api-ecd6fmexb3csacf5.southeastasia-01.azurewebsites.net/api/auth/login
```

Expect: 405 Method Not Allowed (GET on a POST endpoint) → API is up.

Alternatively:

```bash
curl -s -o /dev/null -w "%{http_code}" \
  https://alice-api-ecd6fmexb3csacf5.southeastasia-01.azurewebsites.net/api/auth/login
# Expected: 405
```

---

## Restarting the app

Azure Portal → `alice-api` → **Overview** → **Restart** button.

Or via Azure CLI:

```bash
az webapp restart --name alice-api --resource-group <your-rg>
```

Restart takes ~30 seconds. The first DB connection after restart may take an additional 30-60 seconds if Azure SQL auto-paused.

---

## Viewing logs

### Log stream (live, browser)

Azure Portal → `alice-api` → **Log stream** → wait ~30 seconds for connection.

Look for:
- `Started AliceApiApplication` — app is up
- `HikariPool-1` lines — DB pool activity
- `SQLServerException` — DB connectivity issue

### Application logging (persistent)

By default, App Service does not write to a persistent log file. To enable:

Portal → `alice-api` → **App Service logs** → set **Application logging (filesystem)** to On, level = Information. Logs appear in the Log stream and are retained for ~12 hours.

---

## Managing environment variables

Azure Portal → `alice-api` → **Settings** → **Environment variables**.

Current required variables:

| Variable | Value |
|---|---|
| `DB_HOST` | `alice-db-server.database.windows.net` |
| `DB_PORT` | `1433` |
| `DB_NAME` | `ALICE_Database` |
| `DB_USER` | `alice-admin` |
| `DB_PASSWORD` | *(DB password — share via WhatsApp, never commit)* |
| `DB_ENCRYPT` | `true` |
| `DB_TRUST_SERVER_CERTIFICATE` | `true` |

`PORT` is automatically injected by App Service — do not set it manually.

After changing any env var, click **Apply** then **Confirm**. The app restarts automatically.

---

## Cold-start behaviour

The API itself is always-on (B1 Basic has no CPU quota). Hikari is configured for
lazy initialization, but `SessionSchemaInitializer` deliberately opens a startup DB
connection and applies the idempotent bearer-session extension. If Azure SQL is
paused, startup may wait for it to resume; if the connection or migration cannot
succeed, the API fails closed and does not serve requests with an incompatible auth
schema. Check the deployment/log stream before asking a client to retry.

The production JDBC URL uses encryption with
`DB_TRUST_SERVER_CERTIFICATE=true` for compatibility with the classroom App Service
certificate.

---

## Scaling / tier changes

Current tier: **B1 Basic** (~$13 USD/month, always-on, 1 core, 1.75 GB RAM).

To change tier:

Portal → `alice-api` → **Scale up (App Service plan)** → select new tier → Apply.

> Do not downgrade to F1 Free — it has a 60 CPU-minutes/day quota that gets exhausted by crash-restart loops during incidents.

---

## Firewall / networking

The App Service has a public HTTPS endpoint. Azure SQL has `Allow Azure services` enabled, so App Service can reach it without whitelisting a specific IP. This is the architectural reason the API exists — it removes the need to whitelist every developer's home IP in Azure SQL.

No inbound firewall rules are needed on the App Service side — HTTPS (443) is open by default.

---

## CI/CD authentication — GitHub Actions secrets

Three secrets were auto-generated when GitHub Actions was configured via Azure portal Deployment Center:

| Secret name | What it is |
|---|---|
| `AZUREAPPSERVICE_CLIENTID_307D171DF144424CAD564E425250E75B` | User-assigned managed identity client ID |
| `AZUREAPPSERVICE_TENANTID_986A39862433447CB356B5D53914DC59` | Azure AD tenant ID |
| `AZUREAPPSERVICE_SUBSCRIPTIONID_CE6A38A007EE4061B94BC89FB04E8A12` | Azure subscription ID |

These use OIDC (no long-lived service principal passwords). Do not rotate or replace them manually — if the deployment breaks, reconfigure via Azure portal Deployment Center → GitHub Actions → Authorize again.

---

## In an emergency

**API returning 503 / Application Error:**
1. Check log stream for the startup error.
2. Most common cause: DB env var missing or wrong password. Fix in Environment variables, restart.
3. Second common cause: DB auto-paused. Wait 60s, retry.

**Deployment failing in GitHub Actions:**
1. Check the Actions run log for the failing step.
2. Common: Maven build error (check `alice-api/pom.xml`).
3. Common: OIDC auth expired → reconfigure Deployment Center.

**App crashed and won't restart:**
1. Portal → `alice-api` → Overview → Restart.
2. If still failing: Portal → **Advanced Tools (Kudu)** → Debug Console → check `/home/site/wwwroot/` for the deployed JAR.

**Need to roll back:**
Portal → `alice-api` → **Deployment Center** → **Logs** → find a previous successful deployment → Redeploy.
