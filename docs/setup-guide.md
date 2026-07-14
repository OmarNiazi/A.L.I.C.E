# Setup Guide

End-to-end setup for a fresh laptop. Skim the headings — if you already have JDK 21 and IntelliJ IDEA, jump to [§3 Clone the repo](#3-clone-the-repo).

If anything goes wrong, see [troubleshooting.md](troubleshooting.md).

---

## 1. Install Java 21

The project targets Java 21 (set in [pom.xml](../src/alice/pom.xml)).

**Windows:**
- Download from [Adoptium Temurin 21](https://adoptium.net/temurin/releases/?version=21) (LTS, free).
- Run the installer. Tick "Set JAVA_HOME" and "Add to PATH".

Verify:
```bash
java -version
# Should print: openjdk 21.x.x ...
```

---

## 2. Install IntelliJ IDEA Community

Any Java IDE works, but the project's `.idea/` config and slash-command workflow assume IntelliJ.

- Download [IntelliJ IDEA Community](https://www.jetbrains.com/idea/download/) (free).
- During first launch, install the **Maven** plugin if not bundled (it usually is).

You do NOT need to install Maven separately — the project uses the **Maven wrapper** (`mvnw`), which downloads its own Maven on first use.

---

## 3. Clone the repo

```bash
git clone https://github.com/OmarNiazi/A.L.I.C.E.git
cd A.L.I.C.E
```

Open IntelliJ → **File → Open** → select the `src/alice` folder (the Maven project root, *not* the repo root). IntelliJ will detect the `pom.xml` and import it automatically. Wait for indexing to finish.

---

## 4. Set up the database credential

The DB connection needs a password. We don't commit passwords to git; instead, every teammate has their own copy of `config.properties`.

```bash
# From the repo root:
cp config.properties.example src/alice/src/main/resources/config.properties
```

Open `src/alice/src/main/resources/config.properties` and replace `REPLACE_WITH_PASSWORD` with the real Azure SQL admin password. Get it from Omar via WhatsApp.

The default block points at Azure SQL — if you want to use a local SQL Express instance instead, see the comments inside the file and [docs/runbooks/local-sql.md](runbooks/local-sql.md).

---

## 5. Verify the DB connection

```bash
cd src/alice
.\mvnw compile "-q"
.\mvnw exec:java "-Dexec.mainClass=com.alice.db.DBTest"
```

Expected output:
```
Connected to ALICE_Database successfully!
Server: jdbc:sqlserver://alice-db-server.database.windows.net:1433;...
```

If it says **"is not currently available"**, the Azure DB has auto-paused. Wait 30 seconds and retry — the first connection wakes it.

If it says **"Login failed for user 'alice-admin'"**, your password is wrong (or you forgot to replace `REPLACE_WITH_PASSWORD`).

Other errors → [troubleshooting.md](troubleshooting.md).

---

## 6. Run the app

### Console runner (recommended while GUI is being built)

```bash
.\mvnw exec:java "-Dexec.mainClass=com.alice.ui.ConsoleApp"
```

Or in IntelliJ: right-click [`ConsoleApp.java`](../src/alice/src/main/java/com/alice/ui/ConsoleApp.java) → **Run 'ConsoleApp.main()'**.

You'll see:
```
=============================
        A . L . I . C . E
=============================

1. Login
2. Register
0. Exit
>
```

Use **Register** to create a real SENDER, COURIER, or RECEIVER account, then sign in
with that account. The Azure seed identities are suspended sample-ledger data and do
not provide shared login credentials. If a fresh environment needs its first ADMIN,
register a real-key account and have the database owner perform the one-time bootstrap
role assignment; subsequent promotions should use Manage Users.

Login and registration return a 12-hour bearer session. The desktop keeps its raw
token only in process memory, attaches it to protected requests, and clears it on
logout, local expiry, or a protected `401`.

### JavaFX UI

```bash
.\mvnw javafx:run
```

**Do not use IntelliJ's green play button on the JavaFX entry point.** It bypasses the JavaFX module path arguments and gives `Error: JavaFX runtime components are missing`. Always run JavaFX through the Maven wrapper.

---

## 7. Run the tests

```bash
# Unit tests only (fast, no DB)
.\mvnw test

# Include DB integration tests (requires Azure DB to be online)
.\mvnw test "-Dgroups=integration"
```

A clean check-in should be green on the unit suite. The integration suite hits the live Azure DB and *will wipe* `Users`, `AuthenticationSession`, blockchain tables, etc. on every test method. Don't run it against a DB with data you care about — that's what the seed script is for.

See [src/alice/src/test/java/CLAUDE.md](../src/alice/src/test/java/CLAUDE.md) for testing conventions.

---

## 8. (Optional) Install SSMS or Azure Data Studio

If you'll be touching the DB directly:

- **Azure Data Studio** (cross-platform, lightweight) — recommended for Azure SQL.
- **SQL Server Management Studio (SSMS)** — Windows only; required if you want to manage the local SQL Express fallback.

Connect to:
- **Server:** `alice-db-server.database.windows.net`
- **Database:** `ALICE_Database`
- **Auth:** SQL Login — `alice-admin` + the password from WhatsApp

---

## 9. Read the orientation docs

In rough order of importance:

1. [README.md](../README.md) — quick links by task
2. [docs/project-design.md](project-design.md) — architecture, sequence diagrams, class hierarchy
3. [docs/data-model.md](data-model.md) — DB schema reference
4. [docs/conventions.md](conventions.md) — coding conventions, where new code goes
5. [docs/areas/](areas/) — topical deep-dives (auth, blockchain, console-app, etc.)

When you're ready to write code, [docs/how-to-add-a-uc.md](how-to-add-a-uc.md) walks through the recipe for implementing UC-03 through UC-12.

---

## You should now be able to

- ✅ Register a new user via the console or JavaFX flow
- ✅ Log in with that account and load its role dashboard
- ✅ See `200+` tests pass on `.\mvnw test`
- ✅ See ~14 integration tests pass on `.\mvnw test "-Dgroups=integration"`

If any of these fail, [troubleshooting.md](troubleshooting.md) has the fix.
