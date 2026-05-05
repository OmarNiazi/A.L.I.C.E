# Runbook — Azure SQL Database

Operational procedures for the production database.

| Property | Value |
|---|---|
| Server | `alice-db-server.database.windows.net` |
| Database | `ALICE_Database` |
| Tier | General Purpose Serverless, Gen5 2 vCores |
| Free quota | 100,000 vCore-seconds/month |
| Auto-pause | After 60 minutes of idle |
| Region | Southeast Asia |
| Admin login | `alice-admin` |
| Password | shared via WhatsApp (never committed) |
| Owner | Omar (Azure portal access) |

The `database/alice_database_setup_azure.sql` and `database/alice_seed_data_azure.sql` scripts are the source of truth for schema + seed data.

---

## Connecting

### From the app

The `DBConnection` singleton reads `src/alice/src/main/resources/config.properties` at startup. See [setup-guide.md](../setup-guide.md#4-set-up-the-database-credential).

### From a SQL client

**Azure Data Studio** (recommended):

1. New connection → Type: Microsoft SQL Server
2. Server: `alice-db-server.database.windows.net`
3. Authentication: SQL Login
4. User: `alice-admin`
5. Password: from WhatsApp
6. Database: `ALICE_Database`
7. Encrypt: True; Trust server certificate: True

**Azure Portal**:

Portal → SQL databases → `ALICE_Database` → **Query editor (preview)** → log in with `alice-admin`. Quick for ad-hoc queries.

---

## Auto-pause behaviour

The free serverless tier pauses the database after 60 idle minutes. This is normal.

**Symptoms:**
- First connection attempt: `Database 'ALICE_Database' on server '...' is not currently available. Please retry the connection later.`
- Subsequent attempts within ~30 seconds: same error.
- After 30-60 seconds: connection succeeds.

**Don't**:
- Don't switch to a higher tier — we'd burn through the free quota.
- Don't add retry loops in code unless they handle this 30s window. The user should retry manually for now.

**To temporarily prevent pausing** during a demo:
- Run any query every <60 minutes (a `SELECT 1` is enough).
- Or temporarily disable auto-pause in the portal: Configure → Auto-pause delay → "Never". **Switch it back** afterwards or you'll burn vCore-seconds.

---

## Seed users

Loaded by [`alice_seed_data_azure.sql`](../../database/alice_seed_data_azure.sql). Passwords are SHA-256 hashed.

| Username | Password | Role |
|---|---|---|
| `omar` | `Admin123!` | ADMIN |
| `alice` | `Alice123!` | SENDER |
| `bob` | `Bob123!` | COURIER |
| `charlie` | `Charlie123!` | RECEIVER |

These are present after running the seed script. Real registered users coexist alongside them.

---

## Resetting the schema

> **Destructive — coordinate on WhatsApp before running. Wipes all real data.**

Azure SQL doesn't allow `DROP DATABASE` from a script. To fully reset, we drop and recreate the tables.

### Full reset

1. Open Azure Data Studio (or Portal Query editor) connected to `ALICE_Database`.
2. Drop all objects in FK-respecting order:
   ```sql
   DROP PROCEDURE IF EXISTS dbo.sp_LoginUser;
   DROP PROCEDURE IF EXISTS dbo.sp_GetUser;
   DROP PROCEDURE IF EXISTS dbo.sp_GetAllUsers;
   DROP PROCEDURE IF EXISTS dbo.sp_GetAssetStatus;
   DROP PROCEDURE IF EXISTS dbo.sp_GetAssetTrail;
   DROP PROCEDURE IF EXISTS dbo.sp_GetMyAssets;
   DROP VIEW IF EXISTS dbo.vw_AssetCurrentStatus;
   DROP VIEW IF EXISTS dbo.vw_AssetAuditTrail;
   DROP TABLE IF EXISTS dbo.IntegrityCheckLog;
   DROP TABLE IF EXISTS dbo.AuthenticationSession;
   DROP TABLE IF EXISTS dbo.DamageAssessment;
   DROP TABLE IF EXISTS dbo.DeliveryReceipt;
   DROP TABLE IF EXISTS dbo.CustodyRecord;
   DROP TABLE IF EXISTS dbo.LedgerTransaction;
   DROP TABLE IF EXISTS dbo.Block;
   DROP TABLE IF EXISTS dbo.ShipmentAsset;
   DROP TABLE IF EXISTS dbo.IdentityAlias;
   DROP TABLE IF EXISTS dbo.Users;
   ```
3. Re-run [`database/alice_database_setup_azure.sql`](../../database/alice_database_setup_azure.sql) — recreates tables, views, procs.
4. Re-run [`database/alice_seed_data_azure.sql`](../../database/alice_seed_data_azure.sql) — repopulates seed users + sample shipment.

### Reset just the data (keep schema)

The seed script begins with `DELETE FROM` against every table in FK-respecting order. So:

```sql
-- Just run alice_seed_data_azure.sql by itself
```

This wipes all rows and reinserts the seed data. Faster than a full reset and works as long as the schema is intact.

---

## Schema migrations

Currently informal — when the schema changes, run the new DDL via the portal. There is no automated migration tool.

When you make a schema change:

1. Update [`alice_database_setup_azure.sql`](../../database/alice_database_setup_azure.sql) so a fresh setup matches.
2. Update [`alice_seed_data_azure.sql`](../../database/alice_seed_data_azure.sql) if the new shape needs different seeds.
3. Update [docs/data-model.md](../data-model.md).
4. Apply the change to the live DB via portal.
5. **Notify the team on WhatsApp** — everyone running tests will hit FK errors otherwise.

For Java DAO compatibility, also update the relevant DAO + tests in the same commit.

---

## 2026-05-06 migration — public_key VARCHAR(130) → VARCHAR(200)

**Why:** secp256r1 X.509 DER hex is 182 chars. Old `VARCHAR(130)` forced API-side truncation, which broke ECDSA signature verification — blocking UC-04..UC-06. Widened to `VARCHAR(200)` (18-char margin) and dropped truncation in `alice-api/.../service/AuthService.register`.

**Apply on Azure SQL** (via Portal Query editor or Azure Data Studio):

Easiest path — full reset (kills the one sample shipment, reseeds 4 admins):

1. Run the DROP block from "Resetting the schema" → "Full reset" above.
2. Run [`database/alice_database_setup_azure.sql`](../../database/alice_database_setup_azure.sql) (already updated to VARCHAR(200)).
3. Run [`database/alice_seed_data_azure.sql`](../../database/alice_seed_data_azure.sql) (already updated).
4. Smoke check: `SELECT TOP 1 public_key FROM dbo.Users;` — confirm column is VARCHAR(200) via `EXEC sp_help 'dbo.Users';`.
5. Push the alice-api code (already on disk locally, drop-truncation commit) → GitHub Actions deploys.
6. Verify: register a new user via ConsoleApp → log into Azure SQL → `SELECT LEN(public_key) FROM dbo.Users WHERE username = '<new>';` should return 182.

**Online ALTER alternative** (preserves existing data, but ~20 ALTER statements needed because of FK references on `IdentityAlias.owner_pk` and `AuthenticationSession.public_key`). Skip unless the sample shipment matters — it does not.

**Existing seed admins** (alice/bob/charlie/omar) keep their `'04' + 'X'*128` placeholder keys. Those are 130 chars — still fit in VARCHAR(200) — but are NOT decodable as DER, so they cannot have signatures verified. They remain login-only test users. Any UC needing signature verification must use a freshly registered user.

---

## Rotating the password

If the `alice-admin` password is ever leaked (config.properties committed, etc.):

1. Azure Portal → SQL servers → `alice-db-server` → **Reset password**.
2. Update WhatsApp with the new password.
3. Every teammate updates their `config.properties`.
4. Audit Azure activity logs for any unfamiliar logins during the leak window.

---

## Firewall rules

Azure SQL has a firewall on the server level. To add a new teammate's IP:

1. Portal → `alice-db-server` → **Networking** → **Firewall rules**.
2. **Add a firewall rule** — give it a friendly name (e.g. `umer-home`) and the IP from the connection-failure error message.
3. Save.

`Allow Azure services` is already on.

---

## Cost monitoring

Free tier limits:
- **vCore-seconds**: 100,000/month. Auto-pause during idle keeps this manageable.
- **Storage**: 32 GB. We're nowhere near this.

If we exceed vCore-seconds, the DB pauses until the next month. Monitor at Portal → `ALICE_Database` → **Compute + storage** → "Free offer usage".

---

## Known limitations

- **No `DROP DATABASE`** — must drop tables individually.
- **No `USE DatabaseName`** — every script runs against the connected DB.
- **No `SET LANGUAGE`** — Azure SQL fixes it.
- **`HASHBYTES('SHA2_256', ...)`** works the same as on-prem; matches Java's `MessageDigest.getInstance("SHA-256")` byte-for-byte (both UTF-8 input).

---

## In an emergency

- **DB unreachable for hours?** Check Azure Service Health → outages in Southeast Asia.
- **Can't get in?** Owner (Omar) re-issues the password via portal.
- **Schema corrupted?** Run the full reset above. Coordinate before wiping.
- **VCore-seconds exhausted?** Wait until month-rollover, or temporarily fall back to local SQL Express (see [local-sql.md](local-sql.md)).
