# A.L.I.C.E.

**Asset Ledger and Identity Chain for Enterprises** — a blockchain-based shipment tracking desktop application built for Software Design & Architecture (Semester 4).

A central SQL Server (hosted on Azure) is the single source of truth. All clients run a JavaFX desktop app and connect over the internet. Each user has a cryptographic identity (EC key pair) used to sign transactions; ledger blocks chain-hash to detect tampering.

---

## Quick links

| You want to | Read |
|---|---|
| Set up the project from scratch | [docs/setup-guide.md](docs/setup-guide.md) |
| Understand the architecture | [docs/project-design.md](docs/project-design.md) |
| Find what's done vs. left to build | [memory/project-state.md](memory/project-state.md) and [docs/project-design.md](docs/project-design.md#implementation-status) |
| Fix something that's broken | [docs/troubleshooting.md](docs/troubleshooting.md) |
| Add a new use case (UC-03..UC-12) | [docs/how-to-add-a-uc.md](docs/how-to-add-a-uc.md) |
| Look up the DB schema | [docs/data-model.md](docs/data-model.md) |
| Reset / restore the Azure DB | [docs/runbooks/azure-sql.md](docs/runbooks/azure-sql.md) |
| Read decision history | [docs/decisions/](docs/decisions/) |

---

## Team

Three-person project (see [memory/team.md](memory/team.md) for details):

- Omar Niazi ([@OmarNiazi](https://github.com/OmarNiazi)) — lead architect, blockchain + DB
- Umer Sadan ([@UmerSadan](https://github.com/UmerSadan)) — GUI / JavaFX
- Arslan Hadayat ([@ArslanHadayat](https://github.com/ArslanHadayat))

---

## Tech stack

| Layer | Choice |
|---|---|
| Language | Java 21 |
| UI | JavaFX 21 (FXML + CSS) |
| Build | Maven (via wrapper — `.\mvnw`) |
| Primary DB | Azure SQL Database — `alice-db-server.database.windows.net` |
| Fallback DB | SQL Server Express, local |
| DB driver | mssql-jdbc 12.6 |
| Test framework | JUnit Jupiter 5 |
| Architecture | 5-layer (UI → Service → Domain/Model → Infrastructure) |
| Patterns | GRASP + GoF |

---

## Run the app in 30 seconds (after one-time setup)

```bash
# Console runner — text-based, no JavaFX needed
cd src/alice
.\mvnw exec:java "-Dexec.mainClass=com.alice.ui.ConsoleApp"
```

```bash
# JavaFX UI
cd src/alice
.\mvnw javafx:run
```

First-time setup — including database credentials and tools — is in [docs/setup-guide.md](docs/setup-guide.md).

---

## Project layout

```
A.L.I.C.E/
├── README.md                         ← you are here
├── AGENTS.md                         ← agent-agnostic project guidance (see "AI agents" below)
├── CLAUDE.md                         ← thin pointer + Claude-specific preferences
├── config.properties.example         ← DB credential template
│
├── src/alice/                        ← Maven project root
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd               ← Maven wrapper (no Maven install needed)
│   └── src/
│       ├── main/java/com/alice/
│       │   ├── blockchain/           ← Wallet, Block, Blockchain, CryptoUtil, transactions
│       │   ├── db/                   ← DBConnection, DAOs
│       │   ├── model/                ← User, ShipmentAsset
│       │   ├── service/              ← AuthService (more services coming)
│       │   └── ui/                   ← JavaFX controllers + ConsoleApp
│       ├── main/resources/
│       │   ├── config.properties     ← gitignored — copy from config.properties.example
│       │   ├── fxml/                 ← one .fxml per screen
│       │   └── css/styles.css
│       └── test/java/                ← JUnit 5 tests (unit + DB integration)
│
├── database/
│   ├── alice_database_setup_azure.sql  ← Azure schema (run via portal Query editor)
│   ├── alice_seed_data_azure.sql       ← Azure seed data
│   ├── alice_database_setup.sql        ← Local SQL Express schema (drops + recreates)
│   └── alice_seed_data.sql             ← Local SQL Express seed data
│
├── docs/
│   ├── project-design.md             ← canonical architecture (sequence diagrams, classes, GRASP)
│   ├── setup-guide.md                ← clone → running app (full)
│   ├── troubleshooting.md            ← what to do when X breaks
│   ├── conventions.md                ← coding conventions
│   ├── how-to-add-a-uc.md            ← recipe for implementing UC-03..UC-12
│   ├── data-model.md                 ← readable DB schema reference
│   ├── areas/                        ← topical domain deep-dives
│   ├── decisions/                    ← ADR-001..N — architectural decisions
│   ├── runbooks/                     ← Azure / local DB operational procedures
│   └── handover/                     ← role-handover checklists
│
└── memory/                           ← project state + session log (read by /begin)
    ├── index.md                      ← map of all knowledge artifacts
    ├── project-state.md              ← current focus, last 5 sessions
    ├── session-log.md                ← full session history
    └── team.md                       ← members, roles, ownership
```

---

## AI agents

AI assistants (Claude, Cursor, Copilot, etc.) are used heavily on this project. To avoid duplicating instructions per tool, we use a single agent-agnostic spec.

| File | Purpose |
|---|---|
| [`AGENTS.md`](AGENTS.md) | Single source of truth for AI agent guidance. Project structure, ground rules, memory system. |
| [`CLAUDE.md`](CLAUDE.md) | Thin pointer to `AGENTS.md` + Claude-specific style preferences. |

If you add a new AI tool to your workflow (Cursor, Cline, etc.), create a thin pointer file (e.g. `.cursor/rules/main.mdc`) that defers to `AGENTS.md` and only contains style preferences specific to that tool. Don't duplicate project facts — they belong in `AGENTS.md`.

The `memory/` folder is part of this system. Slash commands like `/begin` (in `.claude/commands/`) read it at session start to load project state.

---

## License

Academic project — Semester 4 SDA coursework.
