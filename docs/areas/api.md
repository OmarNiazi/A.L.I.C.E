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
│   └── AuthController.java         ← @RestController, /api/auth/*
├── service/
│   └── AuthService.java            ← business logic (stateless)
├── db/
│   └── UserDAO.java                ← DataSource injection, try-with-resources per call
├── model/
│   └── User.java                   ← POJO + Role enum (ADMIN/SENDER/COURIER/RECEIVER)
├── dto/
│   ├── LoginRequest.java
│   ├── RegisterRequest.java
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

**Public key truncation** — `publicKeyToHex()` returns a full DER-encoded EC key (~182 hex chars). The `Users.public_key` column is `VARCHAR(130)`, so `AuthService.register()` truncates to 130 characters. This is consistent with the desktop's registration flow.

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

The desktop app (`src/alice/`) currently connects directly to Azure SQL via `DBConnection.java`. The migration plan is:

1. Add `ApiClient.java` to the desktop module — thin HTTP client wrapping these endpoints.
2. Update `AuthService` in the desktop to call `ApiClient` instead of `UserDAO` directly.
3. Remove `DBConnection.java` and the desktop's `UserDAO.java` once all UCs are wired through the API.

This is **not yet implemented**. The desktop still uses direct JDBC today.

---

## See Also

- [docs/runbooks/azure-app-service.md](../runbooks/azure-app-service.md) — restarting, log streaming, env var management
- [docs/areas/database.md](database.md) — Azure SQL connection details and seed users
- [docs/areas/auth.md](auth.md) — full auth flow documentation
