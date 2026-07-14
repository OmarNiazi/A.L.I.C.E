# Database — Setup, Connection & Conventions

## Instance

### Azure SQL (Primary — Internet)
- **Server:** `alice-db-server.database.windows.net`
- **Database:** `ALICE_Database`
- **Tier:** Free — General Purpose Serverless, Gen5 2 vCores, 100k vCore-seconds/month free
- **Auto-pause:** 60 min idle (first connection after pause takes ~30s to resume)
- **Admin login:** `alice-admin` (credentials in `config.properties` — gitignored, share via WhatsApp)
- **Region:** Southeast Asia

### Local SQL Express (Development fallback)
- **Instance:** `LENOVO-LEGION\SQLEXPRESS`
- **Database:** `ALICE_Database`
- **Service account:** `alice_app` (db_owner on ALICE_Database)

## Java Connection

### Via REST API (primary — new path)

Desktop clients should connect through the `alice-api` REST API rather than directly to Azure SQL. This eliminates per-client firewall rules.

```
Desktop App  →  HTTP  →  alice-api (Azure App Service)  →  JDBC  →  Azure SQL
```

See [docs/areas/api.md](api.md) for endpoint reference.

### Direct JDBC (legacy — desktop module only)

`DBConnection.java` — singleton, reads from `config.properties` on classpath. It is
retained for direct DAO/integration-test cleanup and local fallback; normal desktop
application traffic uses the authenticated REST API.

```java
// Built URL format:
"jdbc:sqlserver://{host}:{port};databaseName={name};user={user};password={password};encrypt={encrypt};trustServerCertificate={trustServerCertificate};"
```

## config.properties
`src/alice/src/main/resources/config.properties` — **gitignored, never commit**.
Copy from `config.properties.example` and fill in the password.

```properties
# Azure (default):
db.host=alice-db-server.database.windows.net
db.port=1433
db.name=ALICE_Database
db.user=alice-admin
db.password=<get from Omar via WhatsApp>
db.encrypt=true
db.trustServerCertificate=false

# Local fallback (swap these values):
# db.host=localhost\\SQLEXPRESS
# db.encrypt=false
# db.trustServerCertificate=false
```

Production certificate validation stays enabled by leaving
`db.trustServerCertificate=false`. The local `encrypt=false` fallback does not need a
certificate-trust bypass.

## Azure SQL Scripts
- `database/alice_database_setup_azure.sql` — schema only, no DROP/CREATE/USE (Azure-compatible)
- `database/alice_seed_data_azure.sql` — seed data, no USE statement
- `database/alice_uc12_user_status_migration_azure.sql` - non-destructive UC-12 migration for existing Azure DBs
- `database/alice_bearer_sessions_migration_azure.sql` — non-destructive bearer-session, BCrypt-width, index and constraint migration

Run via Azure Portal → Query editor (preview), or SSMS connected to Azure server.

## Local SQL Server Scripts
- `database/alice_database_setup.sql` — drops and recreates ALICE_Database (local only)
- `database/alice_seed_data.sql` — seed data with USE statement (local only)

**Must be run as Windows Authentication** — `alice_app` cannot DROP/CREATE databases.

**Known blocker (local only):** DROP DATABASE fails if any connection is active.
Resolution: restart SQL Server service via `services.msc`, then immediately run the script.

## Schema — Key Changes from Original Design
The `Users` table was extended during implementation:

```sql
-- Added columns (not in original design doc):
username        NVARCHAR(50)   NOT NULL UNIQUE
password_hash   VARCHAR(255)   NOT NULL   -- BCrypt/adaptive migration formats
account_status  VARCHAR(20)    NOT NULL DEFAULT 'ACTIVE'  -- ACTIVE | SUSPENDED
```

`AuthenticationSession` now stores `token_hash CHAR(64)` and `expires_at
DATETIME2(3)`. Active rows must contain both values. Only the SHA-256 hash of the
opaque bearer token is stored; the raw token remains in the desktop process.

`dbo.sp_LoginUser(@username, @password_hash)` remains for legacy/direct DAO
compatibility. The API fetches the active user by username, verifies standard or
versioned adaptive BCrypt (or a legacy SHA-256 hash), and upgrades a successful
legacy login to an adaptive BCrypt representation.

UC-12 user management uses `dbo.sp_GetAllUsers` for the admin list and direct API DAO updates for role/status changes.

## Seed Data

The Azure seed script creates only deterministic, `SUSPENDED` sample identities so
the demonstration ledger's foreign keys resolve. They are not production accounts
and have no usable credentials. Create real users through `/api/auth/register`, then
have an existing active administrator promote an account when ADMIN access is needed.

The separate local SQL Express seed retains simple demo credentials for local-only,
disposable development. Never copy those credentials or hashes into Azure/production.

## Resetting Azure SQL
Run `alice_database_setup_azure.sql` via Query editor — drops all objects and recreates.
Then run `alice_seed_data_azure.sql`.
