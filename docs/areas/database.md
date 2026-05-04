# Database — Setup, Connection & Conventions

## Instance
- **Type:** SQL Server Express (free tier)
- **Instance name:** `LENOVO-LEGION\SQLEXPRESS`
- **Database:** `ALICE_Database`
- **Host machine:** Omar's laptop (LENOVO-LEGION)

## Java Connection
`DBConnection.java` — singleton pattern, reconnects if closed.

```java
// Current connection string (to be moved to config.properties before packaging)
"jdbc:sqlserver://localhost\\SQLEXPRESS:1433;" +
"databaseName=ALICE_Database;" +
"user=alice_app;" +
"password=REPLACE_WITH_LOCAL_PASSWORD;" +
"encrypt=false;"
```

**Service account:** `alice_app` — dedicated SQL login for the Java app only.
- Has `db_owner` role on `ALICE_Database`
- Created once; teammates don't need their own SQL logins
- Credential will move to `config.properties` before final packaging

## SQL Server Prerequisites (one-time setup per machine)
These must be configured for the app to connect:

1. **SQL Server Browser service** must be Running (disabled by default on Express)
   - `services.msc` → SQL Server Browser → Startup: Automatic → Start
2. **TCP/IP must be enabled** on port 1433
   - SQL Server Configuration Manager → Protocols for SQLEXPRESS → TCP/IP → Enabled
   - IP Addresses tab → IPAll → TCP Port = 1433, TCP Dynamic Ports = (empty)
3. **SQL Server (SQLEXPRESS) service** must be Running
4. **SQL Server Authentication mode** must be enabled
   - SSMS → right-click server → Properties → Security → SQL Server and Windows Auth mode

## Internet Access (Remote Connections) — NOT YET DONE
Required before teammates can connect. Steps when ready:
1. Windows Firewall → inbound rule for TCP port 1433
2. Router → port-forward 1433 to host machine's local IP
3. Optional: DDNS (e.g. no-ip.com) if public IP is dynamic
4. Teammates set DB host in `config.properties` to Omar's public IP/hostname

## Schema — Key Changes from Original Design
The `Users` table was extended during implementation:

```sql
-- Added columns (not in original design doc):
username        NVARCHAR(50)   NOT NULL UNIQUE
password_hash   VARCHAR(64)    NOT NULL   -- SHA-256 hex, lowercase
```

New stored procedure added: `dbo.sp_LoginUser(@username, @password_hash)` — returns user row if credentials match.

## Resetting the Database
The setup script (`database/alice_database_setup.sql`) drops and recreates the database.
**Must be run as Windows Authentication** — the `alice_app` service account does not have sysadmin rights and cannot DROP/CREATE databases.

**Known blocker:** The DROP DATABASE step fails if any connection to ALICE_Database is active.
Resolution: restart SQL Server service via `services.msc`, then immediately run the script before anything reconnects.

## Seed Users
Loaded by `database/alice_seed_data.sql`. Passwords are hashed using `HASHBYTES('SHA2_256', ...)`.

| Username | Password | Role |
|---|---|---|
| `omar` | `Admin123!` | ADMIN |
| `alice` | `Alice123!` | SENDER |
| `bob` | `Bob123!` | COURIER |
| `charlie` | `Charlie123!` | RECEIVER |

## SSMS Access
Use **Windows Authentication** for all admin/schema work in SSMS. The `alice-admin` SQL login exists but is not needed day-to-day — Windows Auth has full sysadmin rights on this machine.
