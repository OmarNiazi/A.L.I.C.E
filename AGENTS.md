# AGENTS.md

Agent-agnostic guidance for AI assistants working in this repository. Read this once per session to establish context.

If you are a human teammate, see [README.md](README.md) instead.

## Project

**A.L.I.C.E.** (Asset Ledger and Identity Chain for Enterprises) — a blockchain-based shipment tracking desktop application. Java implementation in progress. See [docs/project-design.md](docs/project-design.md) for the full architecture.

- **Repository:** https://github.com/OmarNiazi/A.L.I.C.E
- **Team:** 3 people, all `ADMIN` users in the system. See [memory/team.md](memory/team.md).
- **Deployment:** One central Azure SQL Database. Desktop clients connect via the `alice-api` REST API (Azure App Service), which forwards requests to Azure SQL over JDBC. Direct JDBC from the desktop is legacy — being migrated. Role-based access (`ADMIN` / `SENDER` / `COURIER` / `RECEIVER`) enforced in controllers.

## Tech Stack

- **Language:** Java 21
- **UI:** JavaFX 21 (FXML + CSS)
- **Build:** Maven via wrapper (`.\mvnw` — never `mvn`; not installed globally)
- **Database:** Azure SQL Database (primary) — `alice-db-server.database.windows.net`. Local SQL Express is a dev fallback.
- **DB Driver:** `mssql-jdbc 12.6.0.jre11`
- **Test Framework:** JUnit Jupiter 5
- **Architecture:** 5-layer (UI → Service → Domain/Model → Infrastructure)
- **Patterns:** GRASP + GoF
- **REST API:** Spring Boot 3.3.0 (`alice-api/` module) — deployed on Azure App Service B1 Basic. Acts as the network-accessible DB proxy so desktop clients never need Azure SQL firewall rules.

## How to Run

```bash
# JavaFX app — always via Maven wrapper, never IntelliJ's green play button
cd src/alice
.\mvnw javafx:run

# Console runner (text-based — used while GUI is being built)
.\mvnw exec:java "-Dexec.mainClass=com.alice.ui.ConsoleApp"
```

Direct IntelliJ run on the JavaFX app gives `Error: JavaFX runtime components are missing`.

`ConsoleApp` has no JavaFX dependency and *can* be run directly from IntelliJ (right-click → Run).

## Package Structure

```
com.alice.api         ← ApiClient (HTTP wrapper for alice-api REST API)
com.alice.blockchain  ← Wallet, Block, Blockchain, CryptoUtil, Transaction (+4 subtypes)
com.alice.db          ← DBConnection (singleton), DAOs (UserDAO, BlockDAO, ShipmentAssetDAO, TransactionDAO)
com.alice.model       ← User, ShipmentAsset (plain POJOs)
com.alice.service     ← AuthService, ShipmentService (more services coming as UCs are implemented)
com.alice.ui          ← JavaFX controllers + App.java (UI entry) + ConsoleApp.java (console entry)
resources/fxml/       ← one .fxml per screen
resources/css/        ← styles.css (single shared dark theme)
resources/config.properties  ← GITIGNORED — still needed for integration tests (DBConnection)
```

## DB Connection

**Desktop auth and UC-03 shipment initiation now go through the REST API** — `AuthService` and `ShipmentService` call `ApiClient` (HTTP) instead of DAOs directly. `DBConnection.java` is kept for:
- Integration test cleanup (direct `DELETE` in `@BeforeEach`)
- Legacy/direct DAO tests and future UC DAOs until those are also moved to the API

`DBConnection.java` reads `/config.properties` from the classpath at static-init time. **No credentials are hardcoded.**

Integration tests are tagged `@Tag("integration")` and clean up via `DatabaseIntegrationTest.setupDatabase()`. See [docs/runbooks/azure-sql.md](docs/runbooks/azure-sql.md).

## Key Files for Context

| File | Why it matters |
|---|---|
| [docs/project-design.md](docs/project-design.md) | Authoritative architecture — sequence diagrams, API-backed UC pattern, class hierarchies, GRASP map |
| [memory/project-state.md](memory/project-state.md) | Current phase, focus, blockers, last 5 sessions |
| [memory/index.md](memory/index.md) | Map of all knowledge artifacts |
| [src/alice/src/test/java/CLAUDE.md](src/alice/src/test/java/CLAUDE.md) | Testing conventions — prime directive: fix code, not the test |
| [docs/conventions.md](docs/conventions.md) | Naming, package layout, where new code goes |
| [docs/troubleshooting.md](docs/troubleshooting.md) | First stop when builds, API calls, DB writes, tests, or deployment behaviour break |

---

## Repository Layout

```
A.L.I.C.E/
├── AGENTS.md                  ← you are here
├── CLAUDE.md                  ← thin pointer to AGENTS.md + Claude-specific style
├── README.md                  ← human-facing entry point
├── config.properties.example  ← DB credential template
├── src/alice/                 ← Desktop app Maven project (JavaFX + console runner)
├── alice-api/                 ← REST API Maven project (Spring Boot, deployed to Azure App Service)
├── database/                  ← Azure + local SQL setup/seed scripts
├── docs/                      ← architecture, decisions, runbooks
├── memory/                    ← project state, session log, team
└── .claude/commands/          ← /begin, /handoff, /adr, /load-area, /read-history
```

## Ground Rules

- **Single source of truth:** [docs/project-design.md](docs/project-design.md) is the authoritative design reference. Consult it before implementing any class or method, especially the API-backed UC implementation pattern for UC-04 onward.
- **Decision records:** Every significant architectural choice is captured in `docs/decisions/` as a numbered ADR. Use the `/adr` slash command to start a new one.
- **Index integrity:** [memory/index.md](memory/index.md) is the authoritative map of all knowledge artifacts. Any new doc file must be registered there before session handoff.
- **Git metadata:** Only human teammates appear as authors / co-authors in commits. AI agents are not credited.
- **Testing:** Tests fix the code, not the assertion. See [src/alice/src/test/java/CLAUDE.md](src/alice/src/test/java/CLAUDE.md).
- **Troubleshooting first:** When something breaks, read [docs/troubleshooting.md](docs/troubleshooting.md) before proposing or applying fixes. For Desktop/ConsoleApp → API → Azure SQL failures, identify the failing boundary from logs/status codes first (no request in Azure Log stream, `404`, `500`, bad `200 OK`, etc.).
- **Preserve diagnostic detail:** Do not collapse API failures to generic booleans/messages. Surface HTTP status codes and response bodies at the client boundary so SQL/controller errors can be diagnosed from ConsoleApp output.
- **API persistence discipline:** For API-backed UCs, compare controller paths with `ApiClient`, DAO insert order with DB foreign keys, and hash/signature/timestamp logic with the canonical domain classes before changing code. Mocked unit tests do not prove deployed API + Azure SQL behaviour.
- **Risky actions:** Confirm with the user before destructive operations (DROP DATABASE, force-push, deleting unfamiliar files, etc.).

## AI Persistent Memory System

All agents working in this repo must interface with `memory/`:

1. **Read on initialization.** Start by reading [memory/index.md](memory/index.md) and [memory/project-state.md](memory/project-state.md) to establish context. If you support slash commands, emulate the `/begin` workflow.
2. **Update on completion.** At the end of a session, append a new YAML entry to [memory/session-log.md](memory/session-log.md) and update [memory/project-state.md](memory/project-state.md). Emulate the `/handoff` workflow if available.
3. **Log decisions.** Use `docs/decisions/` for architectural choices (`/adr` workflow).

## Agent-Agnostic Philosophy

This file is written to be readable by any AI assistant — Claude, Cursor, Copilot, Cline, custom agents. Tool-specific files (e.g. `CLAUDE.md`) should be **thin pointers** to this file plus tool-specific style preferences only. Do not duplicate project facts in tool-specific files; they will drift.

If you set up a new AI tool, create a one-screen pointer file that:
1. References this file as the source of truth.
2. Contains *only* preferences specific to that tool (e.g. response style, custom slash commands).
