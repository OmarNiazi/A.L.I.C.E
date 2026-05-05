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

## Auth flow

### Registered a user, then logged out, now can't log in

You used the same username twice (case-sensitive). Try a different username, or wipe + reseed the DB.

### Registered a user but lost the private key file

There is no recovery flow. The user can still log in (username + password), but cannot sign blockchain transactions. The pragmatic fix during development is to delete the user from `dbo.Users` and re-register:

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
