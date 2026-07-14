# Runbook — Local SQL Express (Development Fallback)

Use the local DB when:
- Azure has hit its free quota for the month.
- You're working offline.
- You want to experiment without affecting teammates.

The Azure DB is the primary; local is a fallback. Don't develop primarily against local — features that work locally may break on Azure (e.g. T-SQL syntax not supported by Azure SQL).

---

## Install SQL Server Express

1. Download [SQL Server 2022 Express](https://www.microsoft.com/en-us/sql-server/sql-server-downloads).
2. Run the installer → choose **Basic** install.
3. Default instance name will be `<MACHINE_NAME>\SQLEXPRESS`. Note your machine name (`hostname` in cmd).
4. Install [SQL Server Management Studio (SSMS)](https://learn.microsoft.com/en-us/sql/ssms/download-sql-server-management-studio-ssms) — Windows only.

---

## Enable TCP/IP and SQL auth

By default, SQL Express only accepts Windows Authentication and disables TCP/IP. Both need to change.

1. Open **SQL Server Configuration Manager** (search for it in Start).
2. SQL Server Network Configuration → Protocols for `SQLEXPRESS` → **TCP/IP** → enable + restart the SQL Server service.
3. Connect to your instance in SSMS as Windows Auth. Right-click the server → Properties → **Security** → "SQL Server and Windows Authentication mode".
4. Restart the SQL Server service via `services.msc`.

---

## Create the service account

The local schema uses an `alice_app` SQL login (mirrors what the original design assumed before Azure migration).

In SSMS connected as Windows Auth:

```sql
CREATE LOGIN alice_app WITH PASSWORD = '<choose-a-strong-local-password>';
```

Service account permissions (per ADR-001) are scoped to `ALICE_Database` after the database is created.

---

## Run the schema + seed scripts

Both scripts must be run as **Windows Authentication** because `alice_app` doesn't have permissions to `DROP DATABASE` / `CREATE DATABASE`.

```sql
-- 1. Open database/alice_database_setup.sql in SSMS
-- 2. Execute (F5)
```

This drops `ALICE_Database` if it exists, creates it fresh, and creates all tables, views, procs, and the `alice_app` user mapping.

Then:

```sql
-- 1. Open database/alice_seed_data.sql in SSMS
-- 2. Execute (F5)
```

This populates local-only demo users and a sample shipment. Their simple credentials
are for an isolated, disposable SQL Express database only; never reuse or copy them
into Azure/production. Production/Azure accounts must be created through registration
and use the bearer-session/BCrypt flow.

---

## Point the app at local

Edit `src/alice/src/main/resources/config.properties` — comment out the Azure block, uncomment the local block:

```properties
db.host=localhost\\SQLEXPRESS
db.port=1433
db.name=ALICE_Database
db.user=alice_app
db.password=<the-local-password-you-set-above>
db.encrypt=false
db.trustServerCertificate=false
```

With local encryption disabled, no certificate-trust bypass is required.

> Note the **double backslash** in `localhost\\SQLEXPRESS` — Java properties files use `\` as escape. Single backslash silently fails.

Restart the app. `DBTest.main()` should print "Connected to ALICE_Database successfully!"

---

## Common local-only issues

### `DROP DATABASE failed because the database is currently in use`

You have an open connection to `ALICE_Database`. Close all SSMS query tabs pointing at it, then re-run the script.

If that doesn't work, restart the SQL Server service (services.msc → SQL Server (SQLEXPRESS) → Restart) and immediately run the script before anything else can connect.

### `Login failed for user 'alice_app'`

- The `alice_app` login wasn't created — repeat **Create the service account** above.
- Or the password in `config.properties` doesn't match what you set on the login.

### `Cannot find 'localhost\SQLEXPRESS'`

- Single backslash issue (see above).
- Or your instance name isn't `SQLEXPRESS`. Check SQL Server Configuration Manager → SQL Server Services for the actual instance name.
- Or the SQL Server (SQLEXPRESS) service is stopped → start it via services.msc.

### `TCP/IP connection failed`

TCP/IP is disabled. Re-do **Enable TCP/IP and SQL auth** above and restart the service.

---

## Switching back to Azure

Just flip the `config.properties` blocks again — comment local, uncomment Azure. No code changes.

---

## Differences vs. Azure

| Behaviour | Local | Azure |
|---|---|---|
| `DROP DATABASE` | works | not allowed — must drop tables individually |
| `USE ALICE_Database` | works | not allowed — connection is per-database |
| `xp_cmdshell` and other system procs | available | restricted |
| Auto-pause | never | after 60 min idle |
| Encryption (TLS) | optional | required |

If you write SQL that uses local-only features and commit the script, **Azure migrations will break**. Test schema scripts against Azure before committing.

---

## When to wipe the local DB

Whenever feels useful. It's your machine. Re-running [`alice_database_setup.sql`](../../database/alice_database_setup.sql) drops and recreates from scratch, then run [`alice_seed_data.sql`](../../database/alice_seed_data.sql).

No coordination needed — local is private to you.
