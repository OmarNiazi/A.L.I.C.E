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

> **Source contract vs deployed routes:** Endpoint documentation describes the code in
> the current checkout. A route is available from the Azure URL only after that code
> reaches `main` and the App Service deployment succeeds. In particular, a `404` from
> Azure for a route that passes local controller tests usually means the deployed JAR
> is stale; local unit tests do not verify the App Service route table.

### Desktop API base URL

`ApiClient` resolves its base URL at desktop startup in this order:

1. JVM property `alice.api.baseUrl`
2. Environment variable `ALICE_API_BASE_URL`
3. The production Azure URL shown above

Values must be absolute `http://` or `https://` URLs. Trailing slashes are removed.
For local development, set the environment variable before launching, for example
in PowerShell:

```powershell
$env:ALICE_API_BASE_URL = "http://localhost:8080"
.\mvnw javafx:run
```

The JVM property takes precedence when both overrides are present. Tests and tools
can also construct `new ApiClient("http://localhost:8080")` explicitly.

---

## Package Structure

```
com.alice.api
├── AliceApiApplication.java        ← @SpringBootApplication entry point
├── controller/
│   ├── AuthController.java         ← @RestController, /api/auth/*
│   └── ShipmentController.java     ← @RestController, /api/shipments/*
├── service/
│   ├── AuthService.java            ← BCrypt login/register + legacy upgrade
│   └── SessionService.java         ← issue/resolve/revoke opaque sessions
├── security/
│   ├── BearerAuthenticationFilter.java
│   ├── SecurityConfig.java
│   └── SessionPrincipal.java
├── db/
│   ├── AuthenticationSessionDAO.java
│   ├── UserDAO.java                ← DataSource injection, try-with-resources per call
│   └── ShipmentDAO.java            ← UC-03 shipment/block/ledger persistence
├── model/
│   └── User.java                   ← POJO + Role enum (ADMIN/SENDER/COURIER/RECEIVER)
├── dto/
│   ├── LoginRequest.java
│   ├── LoginResponse.java
│   ├── RegisterRequest.java
│   ├── ShipmentRequest.java
│   ├── UserResponse.java
│   └── RegisterResponse.java
└── util/
    └── CryptoUtil.java             ← token hashing, key generation and signatures
```

---

## Endpoints

### Authentication contract

Only `POST /api/auth/login` and `POST /api/auth/register` are public. Every other
route requires:

```http
Authorization: Bearer <opaque-access-token>
```

The token is a Base64URL encoding of 256 random bits. It has a 12-hour absolute
expiry; only its SHA-256 hash is stored in `AuthenticationSession`. Spring Security
does not create servlet sessions: the bearer filter resolves the database-backed
session and live `ACTIVE` user on every request.

Protected controllers obtain public key and role from `SessionPrincipal`. Client
identity is never accepted through `callerPK`, `X-Caller-PK`, or a request-body actor
field. Actor fields remain in signed ledger DTOs, but must equal the authenticated
principal before persistence.

Common protected-route responses are `401` for a missing, malformed, expired,
revoked, or inactive bearer session and `403` for an authenticated principal that
lacks the required role, party relationship, or signer identity.

### POST /api/auth/login

Authenticates an active user with BCrypt. A successful login against a legacy
64-character SHA-256 password hash atomically upgrades that row to an adaptive
BCrypt representation before issuing the session. Historical passwords longer than
BCrypt's 72-byte input limit use the versioned `{bcrypt-sha256}` compatibility form.

**Request:**
```json
{
  "username": "example",
  "password": "<user-supplied-password>"
}
```

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `LoginResponse` JSON | Credentials valid and bearer session issued |
| 401 | `"Invalid username or password."` | Wrong credentials |
| 500 | `"Database error: ..."` | JDBC failure |

**200 body:**
```json
{
  "user": {
    "publicKey":    "3059...",
    "username":     "example",
    "friendlyName": "Example User",
    "role":         "SENDER",
    "accountStatus": "ACTIVE"
  },
  "accessToken": "<opaque-base64url-token>",
  "expiresAt": 1784123456
}
```

`expiresAt` is epoch seconds.

---

### POST /api/auth/register

Registers a new user. Generates an EC key pair, standard-BCrypt-encodes the password,
inserts the user, and issues the same bearer session used by login. Account creation
and first-session insertion share one Spring transaction: a session failure rolls
back the user row so the one-time private key is not stranded behind a partial
registration. New passwords must be at least 6 characters and at most 72 UTF-8 bytes.

**Request:**
```json
{
  "username":     "alice2",
  "password":     "<user-supplied-password>",
  "friendlyName": "Alice",
  "role":         "SENDER"
}
```

Valid `role` values: `SENDER`, `COURIER`, `RECEIVER`. `ADMIN` is not permitted via
this endpoint. In a fresh environment, the database owner performs the controlled
one-time first-admin bootstrap on a real registered account; later promotions go
through authenticated Manage Users.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `RegisterResponse` JSON | Registered successfully |
| 400 | Validation message | Duplicate username, missing/short/over-72-byte input, or invalid self-registration role |
| 500 | `"Database error: ..."` | JDBC failure |

**200 body:**
```json
{
  "user": {
    "publicKey":    "04...",
    "username":     "alice2",
    "friendlyName": "Alice",
    "role":         "SENDER",
    "accountStatus": "ACTIVE"
  },
  "privateKey": "3082...",
  "accessToken": "<opaque-base64url-token>",
  "expiresAt": 1784123456
}
```

> The `privateKey` is returned **once** and is never stored by the API or database.
> The desktop must preserve its encrypted local copy and/or manual backup.

Self-registration is limited on both the GUI and API to `SENDER`, `COURIER`, and
`RECEIVER`. `ADMIN` is assigned by an existing administrator through user
management; it cannot be requested through `/api/auth/register`. To obtain a
signing-capable admin account, self-register one of the allowed roles and have an
existing administrator promote that account; its real key pair remains unchanged.

---

### POST /api/auth/logout

Revokes the bearer session identified by the `Authorization` header. Returns `204`
on success. The desktop clears its process-memory token immediately even if this
best-effort network request cannot complete; expiry remains a server-side fallback.

---

### GET /api/admin/users

UC-12 admin user list. The authenticated principal must be an active `ADMIN`.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `ManagedUserResponse[]` JSON | User list |
| 401 | Authentication message | Bearer session is invalid or unavailable |
| 403 | `"ADMIN role required"` | Authenticated user is not an admin |
| 500 | `"Database error: ..."` | JDBC failure |

Each user row includes `publicKey`, `username`, `friendlyName`, `role`, `accountStatus`, and `createdAt`.

### PATCH /api/admin/users/role

Changes a user's role. The authenticated principal must be an active `ADMIN`.

**Request:**
```json
{
  "targetPublicKey": "04...",
  "role": "COURIER"
}
```

Valid `role` values: `ADMIN`, `SENDER`, `COURIER`, `RECEIVER`.

**Responses:** `200 "Role updated"` | `400` invalid role | `403` non-admin,
inactive admin, or attempted self-demotion | `404` target not found | `500` DB error.

### PATCH /api/admin/users/status

Suspends or reactivates a user account. Suspended accounts cannot log in because API
authentication loads only an `ACTIVE` user; existing sessions also stop resolving
because session lookup joins the live user row.

**Request:**
```json
{
  "targetPublicKey": "04...",
  "accountStatus": "SUSPENDED"
}
```

Valid `accountStatus` values: `ACTIVE`, `SUSPENDED`.

**Responses:** `200 "Status updated"` | `400` invalid status | `403` non-admin,
inactive admin, or attempted self-suspension | `404` target not found | `500` DB error.

The API rejects changes to the calling administrator's own role or status so an
active administrator cannot lock itself out of user management.

---

### GET /api/admin/dashboard

Returns the live data needed by the JavaFX Administrator Console dashboard. The
authenticated principal must be an active `ADMIN`.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `AdminDashboardResponse` JSON | Dashboard summary loaded |
| 401 | Authentication message | Bearer session is invalid or unavailable |
| 403 | `"ADMIN role required"` | Authenticated user is not an admin |
| 500 | `"Database error: ..."` | JDBC failure |

The response includes block height, blocks added today, asset/user counts, the latest integrity-check summary, pending damage count, database name, the seven most recent ledger transactions, and the seven latest block-tip entries. The desktop `AdminDashboardController` uses this endpoint for its metric cards, recent ledger table, chain-tip strip, and system-health panel.

### Operational role policy

An `ACTIVE` `ADMIN` is an operational super-role where the base workflow needs one:
sender/courier/receiver dashboard reads accept the matching role or `ADMIN`, shipment
initiation accepts an active `SENDER` or `ADMIN`, and custody acceptance requires an
active `COURIER` or `ADMIN`. An administrator is not an automatic shipment party:
party-restricted reads, damage reporting and delivery still require the admin wallet
to be the sender, holder, intended receiver, or recorded actor as appropriate.

---

### GET /api/integrity/history

Returns the most recent persisted integrity checks for the administrator history
table. The authenticated principal must be an active `ADMIN`. Results are newest
first.

**Query:** `limit=<1..100>`

`limit` is optional and defaults to `25`.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `IntegrityHistoryResponse[]` JSON | History loaded |
| 400 | `"limit must be between 1 and 100"` | Invalid limit |
| 401 | Authentication message | Bearer session is invalid or unavailable |
| 403 | `"ADMIN role required"` | Authenticated user is not an admin |
| 500 | `"Database error: ..."` | JDBC failure |

Each row contains `checkId`, `performedAt`, `performedByPK`,
`performedByName`, `blocksChecked`, `result`, `mismatchedBlockHeight`, and
`notes`. `performedAt` is epoch milliseconds. Valid result values are `INTACT`,
`TAMPERED`, and `INCOMPLETE`; `mismatchedBlockHeight` and `notes` may be null.

The desktop consumes the display subset through `IntegrityService.getHistory()` and
`ApiClient.IntegrityHistoryResult`; `ApiClient` supplies the bearer token.

---

### GET /api/sender/shipments

Returns the complete shipment list owned by the authenticated principal, newest genesis timestamp
first. Unlike the sender dashboard preview, this endpoint is not capped at ten
rows. The caller must be an active `SENDER` or `ADMIN`, and the query itself is
scoped by `ShipmentAsset.sender_public_key = principal.publicKey`.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `SenderShipmentResponse[]` JSON | Full sender shipment list loaded |
| 401 | Authentication message | Bearer session is invalid or unavailable |
| 403 | Access-requirement message | Authenticated user is not a SENDER/ADMIN |
| 500 | `"Database error: ..."` | JDBC failure |

Each row contains `assetId`, `receiverName`, `currentHolderName`,
`currentStatus`, `genesisTimestamp`, and `blockHeight`. The desktop
`SenderDashboardService.getShipments()` uses this route for the My
Shipments screen; dashboard metrics still come from `/api/sender/dashboard`.

---

### GET /api/shipments/custody/context/{assetId}

Performs the narrow pre-transfer lookup used by Accept Custody. It is deliberately
separate from the party-restricted UC-09 status route because a courier is not yet
a shipment party while an asset is `CREATED`.

The authenticated principal must have role `COURIER` or `ADMIN`. Only
assets in `CREATED` or `IN_TRANSIT` are eligible for this lookup.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | `CustodyContextResponse` JSON | Eligible context loaded |
| 401 | Authentication message | Bearer session is invalid or unavailable |
| 403 | Access-requirement message | Authenticated user has the wrong role |
| 404 | Empty body | Asset does not exist |
| 409 | `"Cannot accept custody from status ..."` | Asset is already in a terminal/ineligible state |
| 500 | `"Database error: ..."` | JDBC failure |

The response contains `assetId`, `currentStatus`, `currentHolderPK`,
`holderName`, `senderName`, and `receiverName`. This read does not mutate custody;
the signed transfer is still submitted separately to
`POST /api/shipments/custody/accept`.

The accept endpoint revalidates the transfer inside the DB transaction. `fromPK` and
`toPK` must be present and different, `toPK` must identify an active
`COURIER`/`ADMIN`, the asset must still be `CREATED` or `IN_TRANSIT`, and `fromPK`
must still be its current holder. It returns `400` for missing/unknown asset input,
`403` for an ineligible recipient, `409` for self-transfer, stale holder, or invalid
state, and `500` for database failures.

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

The `payload` field is the exact string the desktop signed
(`InitiateTransaction.formatPayload()`). Before any DB mutation, the API rebuilds
the canonical payload from the request fields, requires an exact match, and verifies
the ECDSA signature against `senderPK`. The controller first requires `senderPK` to
equal the authenticated principal. The verified payload is then used for `tx_hash`
and persisted in `LedgerTransaction.payload_json`.

**Responses:**

| Status | Body | Meaning |
|---|---|---|
| 200 | empty | Shipment persisted |
| 400 | Request/participant validation message | Malformed UUID/width/payload, invalid receiver, or same sender/receiver wallet |
| 401 | Authentication message | Bearer session is invalid or unavailable |
| 403 | Sender/signature validation message | Principal/signer mismatch, wrong role, or invalid signature |
| 500 | `"Database error: ..."` | DB insert failed, schema drift, FK order issue, or connection failure |

The API validates participants before inserting: the sender must be an active
`SENDER` or `ADMIN`; the distinct recipient must be an active `RECEIVER` or `ADMIN`.

Persistence order matters:

```text
ShipmentAsset -> Block -> LedgerTransaction
```

`LedgerTransaction.block_height` references `Block.block_height`, and `LedgerTransaction.asset_id` references `ShipmentAsset.asset_id`, so parent rows must be inserted before the ledger row.

Hashing on the API side:

```text
canonical  = InitiateTransaction.formatPayload fields  # rebuilt by the API
verify(req.payload == canonical, signature, senderPK)
txHash     = sha256(req.payload + req.signature)        # now verified and field-bound
merkleRoot = sha256(txHash)                              # one transaction block
blockHash  = sha256(height + previousHash + merkleRoot + blockTimestamp)
```

`block_timestamp` is the API's `System.currentTimeMillis()` at insert time; `tx_timestamp` is the client-signed `req.timestamp`. UC-11 reconstruction reads both columns separately.

If this endpoint returns `404` in Azure Log stream, the deployed App Service JAR does not contain the route yet. If it returns `500`, the route exists and `ShipmentDAO` or Azure SQL failed. See [troubleshooting](../troubleshooting.md#desktop--consoleapp--api--database-workflow-fails).

### Receiver damage-first and delivery state rules

`POST /api/shipments/damage/report` permits an `IN_TRANSIT` report from the current
holder or intended receiver. That transition produces `DAMAGED`, allowing the
receiver UI's **Report Damage First** workflow. A post-delivery report is allowed
only from the current holder of a `DELIVERED` asset and produces
`DELIVERED_DAMAGED`. Unrelated or inactive actors receive `403`; invalid starting
states receive `409`.

`POST /api/shipments/delivery/confirm` accepts only the intended receiver and only
from `IN_TRANSIT` or `DAMAGED`. The signed requested status must match persisted
state: intact `IN_TRANSIT` requires `DELIVERED`, while a damage flag or `DAMAGED`
state requires `DELIVERED_DAMAGED`. The API returns `409` rather than silently
rewriting a client-signed status. Both mutation endpoints return the persisted
transaction hash on `200`, `400` for malformed/boundary input or a signed-payload
mismatch, `403` for an inactive/wrong actor or failed ECDSA signature, `409` for an
invalid state transition, and `500` for DB failures. Custody acceptance applies the
same canonical-payload and signature verification using the accepting `toPK`.
Before DAO validation, each controller requires the signed actor field to match the
principal: `senderPK`, `toPK`, `receiverPK`, or `reporterPK` as appropriate.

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
| `DB_TRUST_SERVER_CERTIFICATE` | `true` | Classroom deployment compatibility setting; use `false` for a hardened deployment with a validated trust chain |

No credentials are hardcoded. The `application.properties` file uses `${VAR:default}` syntax.

---

## Key Design Decisions

**Stateless HTTP filter, database-backed sessions** — Spring Security does not create
server-memory or servlet sessions. Instead, a filter authenticates every protected
request from an opaque bearer token whose SHA-256 hash is stored in
`AuthenticationSession`. Resolution joins the live `ACTIVE` user, so suspension and
role changes apply immediately. Controllers receive a `SessionPrincipal`; public
keys supplied by clients are never trusted as request identity.

**Opaque credential lifecycle** — Login and registration issue a 256-bit Base64URL
token with a 12-hour absolute expiry. The database stores only its hash. Logout
revokes the row; the desktop stores the raw token only in process memory and clears
it on logout, local expiry, or any protected `401`.

**Thread-safe DataSource** — `UserDAO` is a singleton `@Repository` with an `@Autowired DataSource`. Each method opens and closes its own `Connection` via try-with-resources. No shared connection objects.

**Fail-closed bearer schema startup** — Hikari itself is configured for lazy
initialization, but `SessionSchemaInitializer` deliberately acquires a connection and
applies the idempotent bearer-session extension during startup. If the database is
unreachable or incompatible, deployment startup fails instead of accepting requests
with an unusable authentication schema.

**Password migration** — New passwords use standard BCrypt and are capped at 72
UTF-8 bytes. A successful login against a legacy 64-character SHA-256 hash verifies
it with a constant-time comparison and upgrades the row immediately. Long historical
passwords use a versioned `{bcrypt-sha256}` adaptive representation; the wider
`Users.password_hash VARCHAR(255)` supports all transition formats. ADR-003 is
superseded by ADR-004.

**Same ledger crypto as desktop** — Key pairs use `secp256r1`; shipment mutation
DAOs rebuild each domain payload and verify `SHA256withECDSA` before changing state
or inserting ledger rows. SHA-256 remains correct for token hashes, transaction
hashes, Merkle roots, and block links; it is no longer the format for new passwords.

**Full public key storage** — `publicKeyToHex()` returns a 182-char secp256r1 X.509
DER hex. `Users.public_key VARCHAR(200)` stores it untruncated (18-char margin).
`AuthService.register()` does not truncate; UC-03 through UC-06 signatures are
verified against these stored/requested signer identities.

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
- UC-02 login/register/logout and protected bearer requests via `AuthService` ->
  `ApiClient` -> `/api/auth/*`
- UC-03 initiate shipment via `ShipmentService` -> `ApiClient` -> `/api/shipments/initiate`
- UC-04, UC-05, UC-06 shipment mutations via signed desktop transactions -> `/api/shipments/*`
- UC-04 pre-transfer lookup via `CustodyService` -> `/api/shipments/custody/context/{assetId}`
- Sender My Shipments read via `SenderDashboardService` -> `/api/sender/shipments`
- UC-09 and UC-10 asset reads via `AssetQueryService` -> `/api/shipments/{assetId}/status|trail`
- UC-11 integrity check and history via `IntegrityService` -> `/api/integrity/check|history`
- UC-12 user management via `UserManagementService` -> `/api/admin/users/*`

Still direct/legacy:
- DB integration test cleanup uses `DBConnection`
- Older DAOs remain in `src/alice/src/main/java/com/alice/db` until all UCs move to the API
- Future UCs should prefer the API-backed pattern in [project-design](../project-design.md#api-backed-uc-implementation-pattern)

---

## See Also

- [docs/runbooks/azure-app-service.md](../runbooks/azure-app-service.md) — restarting, log streaming, env var management
- [docs/areas/database.md](database.md) — Azure SQL connection and schema details
- [docs/areas/auth.md](auth.md) — full auth flow documentation
