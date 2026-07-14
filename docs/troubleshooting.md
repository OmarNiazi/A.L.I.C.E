# Troubleshooting

Symptoms grouped by where they appear. Search this page first before asking the team.

---

## Build / Maven

### `'mvn' is not recognized as the name of a cmdlet`

Maven is not installed globally. **Always use the Maven wrapper** (`.\mvnw`) bundled with the project.

```bash
cd src/alice
.\mvnw <goal>     # PowerShell / Windows
./mvnw <goal>     # bash / Git Bash
```

The wrapper lives at `src/alice/mvnw` (Unix) and `src/alice/mvnw.cmd` (Windows). On first use it downloads its own Maven into `~/.m2/wrapper/dists/` — no separate Maven install needed.

### `.\mvnw : The term '.\mvnw' is not recognized`

You're not in the `src/alice` directory. The wrapper script lives there.

```bash
cd src/alice
.\mvnw -v
```

### `Error: JavaFX runtime components are missing`

You ran the JavaFX app directly (IntelliJ's green play button on `App.java`). JavaFX needs module-path arguments that only the Maven plugin provides.

**Fix:** Always launch the JavaFX UI via:
```bash
.\mvnw javafx:run
```

Or in IntelliJ: open the Maven panel (right side) → Plugins → javafx → `javafx:run`.

The console runner `ConsoleApp` does NOT have this problem — it has no JavaFX dependency and runs directly.

### Maven build hangs on "Downloading from central"

The wrapper is downloading dependencies on first run. Give it 1-2 minutes on a decent connection. If it stalls completely, check your firewall isn't blocking `repo.maven.apache.org`.

### `IBM437` / strange-character compilation errors

Windows `JAVA_TOOL_OPTIONS` may set `file.encoding=IBM437`. The `pom.xml` already overrides this for the test JVM with:
```xml
<argLine>-Dfile.encoding=UTF-8</argLine>
```

If you see encoding issues elsewhere, set the system environment variable:
```
JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8
```

---

## Database — Azure SQL

### `Database 'ALICE_Database' on server '...' is not currently available. Please retry the connection later.`

**Azure SQL Serverless auto-paused** after 60 minutes of idle. The first connection wakes it.

**Fix:** Wait 30-60 seconds and retry. Don't change anything.

This is normal and unavoidable on the free tier. If you need an always-on DB, see [docs/runbooks/azure-sql.md](runbooks/azure-sql.md).

### `Login failed for user 'alice-admin'.`

Wrong password in `config.properties`, OR you never replaced the `REPLACE_WITH_PASSWORD` placeholder.

**Fix:** Open `src/alice/src/main/resources/config.properties` and put the real password (ask Omar via WhatsApp).

### `config.properties not found on classpath`

The file is gitignored — you have to create it from the template.

```bash
cp config.properties.example src/alice/src/main/resources/config.properties
```

Then fill in the password.

### `Cannot open server 'alice-db-server' requested by the login. Client with IP address '...' is not allowed.`

Azure SQL firewall hasn't whitelisted your IP. Omar needs to add it:

1. Azure Portal → `alice-db-server` → **Networking** → **Firewall rules**
2. Add the IP shown in the error
3. Save

---

## Database — Local SQL Express

See [docs/runbooks/local-sql.md](runbooks/local-sql.md) for the full local-DB setup, but the common ones:

### `DROP DATABASE failed because the database is currently in use`

You have an open connection to `ALICE_Database`. Close all SSMS query tabs pointing at it, OR:

```sql
ALTER DATABASE ALICE_Database SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
DROP DATABASE ALICE_Database;
```

(The local setup script does this for you, but a stuck connection can still block it. As a last resort, restart the SQL Server service via `services.msc` and immediately re-run the script before anything else can connect.)

### Local instance name `LENOVO-LEGION\SQLEXPRESS` doesn't exist on your machine

That's Omar's machine name. Replace `LENOVO-LEGION` with your machine's name in `config.properties`. Check via:
```cmd
hostname
```

---

## Tests

### Tests pass locally but fail with `The DELETE statement conflicted with the REFERENCE constraint`

A new FK has been added to a table that the test cleanup doesn't know about. The cleanup is in [`DatabaseIntegrationTest.setupDatabase()`](../src/alice/src/test/java/com/alice/db/DatabaseIntegrationTest.java) — add the new table to the delete sequence (in FK-respecting order: children before parents).

### Test creates a user but next test still finds it

Test cleanup didn't run, OR you have stale data from a manual session. Run the seed script to fully reset:

```bash
.\mvnw test "-Dtest=AnyIntegrationTest" "-Dgroups=integration"
```

Or wipe + reseed: see [docs/runbooks/azure-sql.md](runbooks/azure-sql.md#full-reset).

### `sha256_knownVector_abc_matchesNistExpected` fails

The `JAVA_TOOL_OPTIONS` environment variable is forcing a non-UTF-8 encoding. The `pom.xml` already pins UTF-8 for the test JVM. If it still fails, unset `JAVA_TOOL_OPTIONS` in your shell session and retry. (Past blocker — see session log entry `2026-05-04 23:55`.)

---

## REST API (alice-api)

### Login / register hangs for 30-60 seconds, then succeeds

Normal. Azure SQL serverless auto-pauses after 60 min idle. The API holds the connection attempt open until the DB wakes up (~30-60s). No action needed — just wait.

If it hangs indefinitely (>90s): check the App Service is running (Azure Portal → `alice-api` → Overview → Status = Running).

### `Connection error: connect timed out` or similar IOException in ConsoleApp

The App Service is unreachable. Common causes:

1. **App Service stopped** — Portal → `alice-api` → Overview → Start.
2. **IPv6 routing broken** — If you recently changed network or re-enabled IPv6, GitHub and Azure endpoints may be unreachable. Fix: disable IPv6 on the Wi-Fi adapter (ncpa.cpl → adapter properties → uncheck IPv6). This was a confirmed blocker on the dev machine.
3. **GitHub Actions deploy failed mid-way** — App Service may be in a bad state. Portal → `alice-api` → Restart, then wait 60s.

### `Connection error: (503) / ApplicationError`

App Service is up but the JAR crashed on startup. Check the log stream:

Portal → `alice-api` → **Log stream** — look for the error.

Most common cause: missing or wrong `DB_PASSWORD` env var.

Fix: Portal → `alice-api` → Settings → Environment variables → verify `DB_PASSWORD` is set and correct. Apply → app restarts automatically.

### `Login failed (500): Database error: ...`

API reached the DB but the query failed. Causes:
- Wrong `DB_USER` or `DB_PASSWORD` in App Service env vars
- Azure SQL schema out of sync with the deployed API (for example, missing bearer
  columns or a too-narrow password column)
- DB quota exhausted (100k vCore-seconds/month) — check Portal → `ALICE_Database` → Compute + storage

If this appeared immediately after the bearer/BCrypt deployment, apply
`database/alice_bearer_sessions_migration_azure.sql` and verify
`Users.password_hash` is `VARCHAR(255)`. New registration passwords must also fit
within 72 UTF-8 bytes.

### Protected request returns `401 Unauthorized`

`401` means authentication failed before the controller's business authorization:

- no `Authorization: Bearer ...` header;
- malformed token/header;
- token expired (12-hour absolute lifetime), was revoked by logout, or has no active
  `AuthenticationSession` row;
- the linked user is now suspended; or
- an old desktop client is calling the newly secured API.

The desktop deliberately stores the token only in process memory. `ApiClient` clears
it on local expiry or any protected `401` and raises `SessionExpiredException`; sign
in again. If every new login immediately fails, compare API and database deployment
versions and verify active session rows have non-null `token_hash` and `expires_at`.
Never log or paste a raw access token into diagnostics.

### Protected request returns `403 Forbidden`

The bearer session is valid, but the live principal lacks permission. Check the
current `Users.role`, `account_status`, shipment-party relationship, and—for UC-03
through UC-06—that the signed actor field equals the principal public key. Do not fix
this by adding a caller public key to a query parameter or custom header.

### Desktop / ConsoleApp → API → Database workflow fails

Current network path:

```text
Desktop or ConsoleApp
  -> ApiClient
  -> HTTPS request with Authorization: Bearer <token>
  -> Spring Security bearer filter -> SessionPrincipal
  -> Spring controller
  -> API DAO
  -> Azure SQL over JDBC
```

Do not debug this as one large failure. Locate the boundary that failed.

#### Console shows connection error or timeout

The request likely did not complete at the HTTP layer.

Likely causes:
- App Service stopped, restarting, or cold-starting.
- Azure SQL auto-paused and the first DB-backed request is waiting for wake-up.
- Network/DNS/firewall issue on the desktop machine.
- The resolved `ApiClient` base URL points to the wrong host (JVM property,
  environment override, or production default).

Diagnosis:
- Open Azure Log stream before retrying from ConsoleApp.
- If no request appears in Log stream, the desktop did not reach the API.
- If the request appears but takes 30-60 seconds before DB logs, Azure SQL was waking up.

#### Azure Log stream shows `404 NOT_FOUND`

The request reached the API host, but Spring did not find a matching route.

Likely causes:
- The endpoint exists locally but the commit was not pushed.
- GitHub Actions deploy has not completed.
- Azure App Service is still running an older JAR.
- Client path and controller path do not match exactly.

Diagnosis:
- Compare `ApiClient` path with the controller `@RequestMapping` + method mapping.
- Check GitHub Actions for the latest `main` deploy.
- Restart `alice-api` if Azure still serves an old route table after a successful deploy.

#### Azure Log stream shows `500 INTERNAL_SERVER_ERROR`

The route exists. Spring entered the controller, then service/DAO/database logic failed.

Likely causes:
- SQL FK insert order is wrong. Parent rows must exist before child rows.
- Java DAO insert order does not match schema constraints.
- DB schema in Azure differs from the schema expected by the current Java code.
- Hash/signature/timestamp data persisted by the API does not match the domain formula.
- Required App Service environment variables are missing or wrong.
- Concurrent writes race on a manually computed ID or height, such as `MAX(block_height) + 1`.

Diagnosis:
- Make the desktop client include HTTP status and response body in thrown errors.
- Check the API controller catch block. If it returns `"Database error: ..."`, preserve that message at the client boundary.
- Read the schema first, then the DAO. Most API 500s in this project come from FK order or schema drift.
- For blockchain writes, compare API-side hash construction with the canonical domain methods in `com.alice.blockchain`.

#### Request returns `200 OK` but later reads or integrity checks are wrong

The write succeeded physically, but the stored data may not match the domain contract.

Likely causes:
- Block hash was computed from different values than the values stored in SQL.
- `block_timestamp` stored in SQL differs from the timestamp used in `block_hash`.
- API used `txHash` directly as the merkle root, while `Block.computeMerkleRoot()` hashes the concatenated transaction hashes.
- Transaction count, sequence number, or current asset status was not updated consistently.
- API duplicated domain formulas instead of reusing or matching the domain implementation exactly.

Diagnosis:
- Recompute hashes from the persisted DB rows and compare with stored hashes.
- Check `Block.computeHash()`, `Block.computeMerkleRoot()`, and the transaction subtype `formatPayload()` before changing API persistence logic.
- Treat payload/hash/signature formats as stable contracts. Small formula changes break historical verification.

#### Unit tests pass but the deployed workflow fails

This usually means the tests mocked the failing boundary.

Examples:
- Desktop service tests may mock `ApiClient`, so they do not hit HTTP or Azure.
- Controller tests may mock the DAO, so they do not exercise SQL constraints.
- DAO tests may pass locally but Azure may have a different schema.

Diagnosis:
- Add at least one integration test or manual smoke test that follows the real path.
- For API DB bugs, test the real DAO against the real schema.
- For deployment bugs, trust Azure Log stream over local unit tests.

#### Public key and signature pitfalls

Public keys are stored full-length: `Users.public_key VARCHAR(200)` holds the 182-char secp256r1 X.509 DER hex with margin. `AuthService.register()` no longer truncates. ECDSA verification (`CryptoUtil.verify`) works against any registered user's stored public key.

UC-03 through UC-06 reject a request before DB mutation when the signed actor does
not equal the authenticated principal, its submitted payload
does not exactly match the canonical request fields or its ECDSA signature does not
verify against the acting public key. A `400` indicates a malformed/field-mismatched
request; a `401` indicates the bearer session; a `403` can indicate actor
authorization, signer/principal mismatch, or signature failure.

Azure seed identities use placeholder keys, are suspended, and are not login users.
Any login or signature workflow must use a freshly registered account whose stored
public key is real DER.

To exercise operational ADMIN writes, self-register a SENDER/COURIER/RECEIVER and
have an existing admin promote it through Manage Users. In a fresh environment with
no usable administrator, the database owner performs that one-time bootstrap role
assignment. Promotion preserves the real key pair; `/api/auth/register`
intentionally rejects direct ADMIN registration.

Take care:
- Keep private keys client-side only. The API should receive signatures, not private keys.
- Width regression guard: `CryptoUtilTest.publicKeyToHex_secp256r1_x509Der_hexLengthIs182` pins the 182-char invariant. If you change curves or encoding, that test fires.

### AuthServiceTest integration tests fail with IOException / timeout

`AuthServiceTest` now tests end-to-end through the API. Tests require:
- Internet access from the machine running them
- App Service running and healthy
- Azure SQL not exhausted

If the App Service is down or sleeping, tests will time out after 60s per call. Fix the App Service first, then re-run.

Note: `cleanUsers()` still uses `DBConnection` directly (direct JDBC for cleanup) — so `config.properties` is still required to run integration tests, even though `AuthService` itself no longer uses it.

### "How do I see what requests hit the API in real time?"

Azure Portal → `alice-api` → **Log stream** → connect → log in from ConsoleApp. You should see:

```
DEBUG  POST "/api/auth/login", parameters={}
INFO   HikariPool-1 - Start completed.   ← only on first request after idle
DEBUG  Completed 200 OK
```

DispatcherServlet DEBUG logging is already enabled in `application.properties`.

### The API URL changed / use a local API

Do not edit `ApiClient` just to switch environments. URL resolution precedence is:

1. JVM property `-Dalice.api.baseUrl=https://...`
2. Environment variable `ALICE_API_BASE_URL`
3. The production Azure default compiled into `ApiClient`

For PowerShell:

```powershell
$env:ALICE_API_BASE_URL = "http://localhost:8080"
.\mvnw javafx:run
```

If an override appears to be ignored, check whether the higher-priority JVM
property is also set, then restart the desktop process. The value must be an
absolute HTTP(S) URL; a trailing slash is accepted and normalized. Change the
compiled default only when the repository-wide production endpoint permanently
changes.

---

## Auth flow

### Registered a user, then logged out, now can't log in

Confirm the username/password, then inspect `Users.account_status`: suspended users
cannot authenticate. If this began after the bearer/BCrypt rollout, apply the bearer
migration so `password_hash` is `VARCHAR(255)`. A legacy 64-character SHA-256 row is
valid only until its next successful login, when the API upgrades it to an adaptive
BCrypt representation. Historical passwords beyond 72 UTF-8 bytes use the versioned
`{bcrypt-sha256}` compatibility form; ordinary new registrations reject such input.

If registration—not login—reports that the username already exists, choose another
username or deliberately remove the disposable account and its dependent rows.

### Registered a user but lost the private key file

First try logging in with the same password on the machine used for registration.
`AuthService` automatically decrypts that account's
`~/.alice/keys/<sha256-public-key>.dat`, verifies it against the account public key,
and caches it for the session. A matching legacy `~/.alice/keystore.dat` is copied
into the account-specific store after verification. A manual `.key` or `.txt` backup
can also be loaded from Profile.

If both the encrypted local store and manual backup are gone, there is no server-side
recovery flow. The user can still log in but cannot sign blockchain transactions.
The pragmatic fix during development is to delete the user from `dbo.Users` and
re-register:

```sql
DELETE FROM dbo.AuthenticationSession WHERE public_key IN (SELECT public_key FROM dbo.Users WHERE username = 'X');
DELETE FROM dbo.IdentityAlias WHERE owner_pk IN (SELECT public_key FROM dbo.Users WHERE username = 'X');
DELETE FROM dbo.Users WHERE username = 'X';
```

(See ADR-002 — recovery is intentionally not implemented.)

---

## Git

### `memory/` is showing as modified files I don't want to commit

`memory/` is intentionally **not** in `.gitignore`. We want to track project state. But files like `memory/session-log.md` are large; commit them at session boundaries via `/handoff`, not after every change.

If you accidentally staged something you didn't mean to:
```bash
git restore --staged memory/<file>
```

### `config.properties` accidentally committed

It's in `.gitignore`, but if it slipped through (e.g. via `git add -f`):

```bash
git rm --cached src/alice/src/main/resources/config.properties
git commit -m "remove leaked config.properties"
```

**Then rotate the password immediately** — assume the leaked password is compromised. See [docs/runbooks/azure-sql.md](runbooks/azure-sql.md#rotate-password).

---

## Destructive recovery

### "I corrupted the Azure DB schema and need to reset it"

See [docs/runbooks/azure-sql.md — Full reset](runbooks/azure-sql.md#full-reset). Procedure:

1. Connect via Azure Portal → Query editor (preview).
2. Drop all objects: run [`database/alice_database_setup_azure.sql`](../database/alice_database_setup_azure.sql) — but Azure SQL doesn't allow `DROP DATABASE`, so the script just creates tables. To wipe, you need to drop the tables manually (FK order) before re-running. The runbook has the sequence.
3. Re-run [`database/alice_seed_data_azure.sql`](../database/alice_seed_data_azure.sql).

**This wipes everyone's data.** Coordinate on WhatsApp first.

### "I corrupted the local SQL Express schema"

```bash
# In SSMS connected to LENOVO-LEGION\SQLEXPRESS as Windows Auth:
# Run database/alice_database_setup.sql (drops + recreates) then alice_seed_data.sql
```

### "I deleted my private key file"

Already covered above — delete the user row + re-register.

### "I accidentally pushed a sensitive file"

Force-pushing rewrites history but doesn't remove the file from forks/clones already made. **Assume the leak is permanent.** Rotate the secret (Azure password, etc.) and learn from it. Don't `git push --force` to main without coordinating on WhatsApp.

---

## Asking for help

Before pinging the team:

1. Re-read this doc.
2. Search the project's `memory/session-log.md` — someone may have hit this before. Use `/read-history <keyword>` if you have Claude Code.
3. Try `git log --all --grep=<keyword>` for related commits.
4. If still stuck, post in the team WhatsApp with: error message, the command that produced it, and what you've tried.
