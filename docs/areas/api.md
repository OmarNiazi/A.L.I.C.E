# REST API — alice-api

Spring Boot 3.3.0 REST API. Acts as the network-accessible intermediary between desktop clients and Azure SQL. Eliminates the need for per-client Azure SQL firewall rules.

```
Desktop App  →  REST API (Alice App Service)  →  JDBC  →  Azure SQL
```

---

## Deployment

| Property | Value |
|---|---|
| Module | `alice-api/` at repo root |
| Runtime | Java 21, Spring Boot 3.3.0, embedded Tomcat |
| Hosting | Azure App Service — `alice-api` |
| Plan | B1 Basic (Linux, always-on — no CPU quota like F1 Free) |
| URL | `https://alice-api-ecd6fmexb3csacf5.southeastasia-01.azurewebsites.net` |
| Region | Southeast Asia (co-located with Azure SQL) |
| CI/CD | GitHub Actions — `.github/workflows/main_alice-api.yml` |

Every push to `main` triggers: Maven build → upload JAR → deploy to App Service.

---

## Package Structure

```
com.alice.api
├── AliceApiApplication.java        ← @SpringBootApplication entry point
├── controller/
│   ├── AuthController.java         ← @RestController, /api/auth/*
│   └── ShipmentController.java     ← @RestController, /api/shipments/*
├── service/
│   └── AuthService.java            ← business logic (stateless)
├── db/
│   ├── UserDAO.java                ← DataSource injection, try-with-resources per call
│   └── ShipmentDAO.java            ← UC-03 shipment/block/ledger persistence
├── model/
│   └── User.java                   ← POJO + Role enum (ADMIN/SENDER/COURIER/RECEIVER)
├── dto/
│   ├── LoginRequest.java
│   ├── RegisterRequest.java
│   ├── ShipmentRequest.java
│   ├── UserResponse.java
│   └── RegisterResponse.java
└── util/
    └── CryptoUtil.java             ← sha256(), generateKeyPair() (secp256r1)
```

---

## Endpoints

### POST /api/auth/login

Authenticates a user. SHA-256 hashes the password, calls `dbo.sp_LoginUser`.

**Request:**
```json
{
  "username": "omar",
  "password": "Admin123!"
}
```

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `UserResponse` JSON | Credentials valid |
| 401 | `"Invalid username or password."` | Wrong credentials |
| 500 | `"Database error: ..."` | JDBC failure |

**200 body:**
```json
{
  "publicKey":    "04dddddddddddddddddddddddddd...",
  "username":     "omar",
  "friendlyName": "Omar",
  "role":         "ADMIN"
}
```

---

### POST /api/auth/register

Registers a new user. Generates EC key pair, hashes password, inserts into DB.

**Request:**
```json
{
  "username":     "alice2",
  "password":     "Alice123!",
  "friendlyName": "Alice",
  "role":         "SENDER"
}
```

Valid `role` values: `SENDER`, `COURIER`, `RECEIVER`. `ADMIN` is not permitted via this endpoint — admins are DB-seeded.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `RegisterResponse` JSON | Registered successfully |
| 400 | `"Username already taken."` | Duplicate username |
| 500 | `"Database error: ..."` | JDBC failure |

**200 body:**
```json
{
  "user": {
    "publicKey":    "04...",
    "username":     "alice2",
    "friendlyName": "Alice",
    "role":         "SENDER"
  },
  "privateKey": "3082..."
}
```

> The `privateKey` is returned **once** and never stored. The client must save it immediately.

---

### GET /api/admin/users

UC-12 admin user list. `callerPK` must belong to an `ADMIN` user.

**Query:** `callerPK=<admin public key>`

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `ManagedUserResponse[]` JSON | User list |
| 403 | `"ADMIN role required"` / `"Caller not recognised"` | Caller is not an admin |
| 500 | `"Database error: ..."` | JDBC failure |

Each user row includes `publicKey`, `username`, `friendlyName`, `role`, `accountStatus`, and `createdAt`.

### PATCH /api/admin/users/role

Changes a user's role. `callerPK` must belong to an `ADMIN` user.

**Request:**
```json
{
  "targetPublicKey": "04...",
  "role": "COURIER"
}
```

Valid `role` values: `ADMIN`, `SENDER`, `COURIER`, `RECEIVER`.

**Responses:** `200 "Role updated"` | `400` invalid role | `403` non-admin | `404` target not found | `500` DB error.

### PATCH /api/admin/users/status

Suspends or reactivates a user account. Suspended accounts cannot log in because `sp_LoginUser` filters to `account_status = 'ACTIVE'`.

**Request:**
```json
{
  "targetPublicKey": "04...",
  "accountStatus": "SUSPENDED"
}
```

Valid `accountStatus` values: `ACTIVE`, `SUSPENDED`.

**Responses:** `200 "Status updated"` | `400` invalid status | `403` non-admin | `404` target not found | `500` DB error.

---

### GET /api/admin/dashboard

Returns the live data needed by the JavaFX Administrator Console dashboard. `callerPK` must belong to an `ADMIN` user.

**Query:** `callerPK=<admin public key>`

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `AdminDashboardResponse` JSON | Dashboard summary loaded |
| 403 | `"ADMIN role required"` / `"Caller not recognised"` | Caller is not an admin |
| 500 | `"Database error: ..."` | JDBC failure |

The response includes block height, blocks added today, asset/user counts, the latest integrity-check summary, pending damage count, database name, the seven most recent ledger transactions, and the seven latest block-tip entries. The desktop `AdminDashboardController` uses this endpoint for its metric cards, recent ledger table, chain-tip strip, and system-health panel.

---

### POST /api/shipments/initiate

Creates a shipment asset and the first ledger entry for that asset. The desktop service builds and signs an `InitiateTransaction`; the API persists the asset, block, and ledger row in one DB transaction.

**Request:**
```json
{
  "assetId":      "87593cb4-a476-48dd-bdac-1bad0b10862a",
  "senderPK":     "3059301306072a8648ce3d020106082a8648ce3d030107...",
  "receiverPK":   "04cccccccccccccccccccccccccccccccccccccccccccc...",
  "metadataJson": "{\"item\":\"Laptop\"}",
  "timestamp":    1714935157000,
  "signature":    "3045022100...",
  "payload":      "GENESIS|<assetId>|<senderPK>|<receiverPK>|<sha256(metadataJson)>|<timestamp>"
}
```

The `payload` field is the exact string the desktop signed (`InitiateTransaction.formatPayload()`). The API does NOT recompute it per UC; it uses the client-supplied `payload` for `tx_hash` and persists it in `LedgerTransaction.payload_json`. This keeps per-UC payload formulas in one place (the domain) so UC-04..UC-06 plug into the same flow.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | empty | Shipment persisted |
| 500 | `"Database error: ..."` | DB insert failed, schema drift, FK order issue, or connection failure |

Persistence order matters:

```text
ShipmentAsset -> Block -> LedgerTransaction
```

`LedgerTransaction.block_height` references `Block.block_height`, and `LedgerTransaction.asset_id` references `ShipmentAsset.asset_id`, so parent rows must be inserted before the ledger row.

Hashing on the API side:

```text
txHash     = sha256(req.payload + req.signature)        # payload supplied by client
merkleRoot = sha256(txHash)                              # one transaction block
blockHash  = sha256(height + previousHash + merkleRoot + blockTimestamp)
```

`block_timestamp` is the API's `System.currentTimeMillis()` at insert time; `tx_timestamp` is the client-signed `req.timestamp`. UC-11 reconstruction reads both columns separately.

If this endpoint returns `404` in Azure Log stream, the deployed App Service JAR does not contain the route yet. If it returns `500`, the route exists and `ShipmentDAO` or Azure SQL failed. See [troubleshooting](../troubleshooting.md#desktop--consoleapp--api--database-workflow-fails).

---

## Configuration — Environment Variables

The API reads all DB config from environment variables set in Azure App Service → Settings → Environment variables.

| Variable | Default (fallback) | Description |
|---|---|---|
| `PORT` | `8080` | HTTP port (App Service injects this automatically) |
| `DB_HOST` | `alice-db-server.database.windows.net` | SQL Server hostname |
| `DB_PORT` | `1433` | SQL Server port |
| `DB_NAME` | `ALICE_Database` | Database name |
| `DB_USER` | `alice-admin` | SQL login username |
| `DB_PASSWORD` | *(empty)* | SQL login password — **must be set** |
| `DB_ENCRYPT` | `true` | TLS encryption (`true` for Azure, `false` for local SSMS bypass) |

No credentials are hardcoded. The `application.properties` file uses `${VAR:default}` syntax.

---

## Key Design Decisions

**Stateless API** — `AuthService` in alice-api has no `currentUser` static field. Session state is the client's responsibility (desktop app stores the logged-in `User` locally after a successful login call).

**Thread-safe DataSource** — `UserDAO` is a singleton `@Repository` with an `@Autowired DataSource`. Each method opens and closes its own `Connection` via try-with-resources. No shared connection objects.

**HikariCP cold-start tolerance** — `spring.datasource.hikari.initialization-fail-timeout=-1` prevents startup failure when Azure SQL is auto-paused. The first actual request may take 30-60 seconds if the DB needs to wake up; subsequent requests are normal speed.

**Same crypto as desktop** — `CryptoUtil.sha256()` uses `MessageDigest("SHA-256")` with UTF-8 bytes, identical to the desktop module. Password hashes are compatible. Key pairs use `secp256r1` (same as desktop).

**Full public key storage** — `publicKeyToHex()` returns a 182-char secp256r1 X.509 DER hex. `Users.public_key VARCHAR(200)` stores it untruncated (18-char margin). `AuthService.register()` does NOT truncate. This unblocks ECDSA verification for UC-04..UC-06.

**API owns persistence for migrated UCs** — desktop services should build/sign domain requests and call `ApiClient`; API DAOs should perform DB writes. Direct desktop JDBC is legacy for migrated flows.

---

## Building Locally

```bash
# From repo root — NOT from alice-api/ (Spring Boot plugin needs it)
mvn clean package -f alice-api/pom.xml -DskipTests

# Run locally (needs env vars or falls back to defaults in application.properties)
java -jar alice-api/target/alice-api.jar
```

Or set environment variables before running:
```bash
set DB_PASSWORD=yourpassword
java -jar alice-api/target/alice-api.jar
```

---

## GitHub Actions CI/CD

Workflow: `.github/workflows/main_alice-api.yml`

1. **Trigger:** push to `main` (or manual `workflow_dispatch`)
2. **Build job:** `mvn clean install -f alice-api/pom.xml -DskipTests` → uploads `alice-api/target/alice-api.jar` as artifact
3. **Deploy job:** downloads artifact → OIDC login to Azure → `azure/webapps-deploy@v3` → pushes JAR to App Service

Authentication uses a user-assigned managed identity; credentials are stored as GitHub repository secrets (`AZUREAPPSERVICE_CLIENTID_*`, `AZUREAPPSERVICE_TENANTID_*`, `AZUREAPPSERVICE_SUBSCRIPTIONID_*`). These were auto-generated by the Azure portal's "Deployment Center" when the GitHub Actions provider was configured — do not rotate manually.

---

## Relationship to Desktop Module

The desktop app (`src/alice/`) is being migrated away from direct Azure SQL access.

Implemented through the API:
- UC-02 login/register via `AuthService` -> `ApiClient` -> `/api/auth/*`
- UC-03 initiate shipment via `ShipmentService` -> `ApiClient` -> `/api/shipments/initiate`
- UC-04, UC-05, UC-06 shipment mutations via signed desktop transactions -> `/api/shipments/*`
- UC-09 and UC-10 asset reads via `AssetQueryService` -> `/api/shipments/{assetId}/status|trail`
- UC-11 integrity check via `IntegrityService` -> `/api/integrity/check`
- UC-12 user management via `UserManagementService` -> `/api/admin/users/*`

Still direct/legacy:
- DB integration test cleanup uses `DBConnection`
- Older DAOs remain in `src/alice/src/main/java/com/alice/db` until all UCs move to the API
- Future UCs should prefer the API-backed pattern in [project-design](../project-design.md#api-backed-uc-implementation-pattern)

---

## See Also

- [docs/runbooks/azure-app-service.md](../runbooks/azure-app-service.md) — restarting, log streaming, env var management
- [docs/areas/database.md](database.md) — Azure SQL connection details and seed users
- [docs/areas/auth.md](auth.md) — full auth flow documentation
