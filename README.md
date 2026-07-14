# A.L.I.C.E.

**Asset Ledger and Identity Chain for Enterprises** — a blockchain-based shipment tracking desktop application built for Software Design & Architecture (Semester 4).

A central SQL Server (hosted on Azure) is the single source of truth. All clients run a JavaFX desktop app and connect over the internet. Each user has a cryptographic identity (EC key pair) used to sign transactions; ledger blocks chain-hash to detect tampering.

---

## Quick links

| You want to | Read |
|---|---|
| Set up the project from scratch | [docs/setup-guide.md](docs/setup-guide.md) |
| Understand the architecture | [docs/project-design.md](docs/project-design.md) |
| Find what's done vs. left to build | [docs/project-design.md](docs/project-design.md#implementation-status) |
| Fix something that's broken | [docs/troubleshooting.md](docs/troubleshooting.md) |
| Add a new use case (UC-03..UC-12) | [docs/how-to-add-a-uc.md](docs/how-to-add-a-uc.md) |
| Look up the DB schema | [docs/data-model.md](docs/data-model.md) |
| Reset / restore the Azure DB | [docs/runbooks/azure-sql.md](docs/runbooks/azure-sql.md) |
| Read decision history | [docs/decisions/](docs/decisions/) |

---

## Download and install

Get the newest desktop build from the [latest release](https://github.com/OmarNiazi/A.L.I.C.E/releases/latest).

| Platform | Downloads |
|---|---|
| Windows | `ALICE-Setup-<version>.exe` installation wizard and portable ZIP |
| macOS | DMG installer and portable app-image archive |
| Linux | DEB installer and portable app-image archive |

The packages include a Java 21 runtime, so Java does not need to be installed separately. The desktop app connects to the hosted API; users do not need database credentials, SQL firewall setup, or `config.properties`.

These semester-project builds are unsigned. Windows SmartScreen, macOS Gatekeeper, or Linux package tools may warn about an unknown/untrusted publisher; only allow the file after confirming it came from the official release above.

---

## Team

Three-person project:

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

Developer setup and optional local-database tools are in [docs/setup-guide.md](docs/setup-guide.md).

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
└── docs/
    ├── project-design.md             ← canonical architecture (sequence diagrams, classes, GRASP)
    ├── setup-guide.md                ← clone → running app (full)
    ├── troubleshooting.md            ← what to do when X breaks
    ├── conventions.md                ← coding conventions
    ├── how-to-add-a-uc.md            ← recipe for implementing UC-03..UC-12
    ├── data-model.md                 ← readable DB schema reference
    ├── areas/                        ← topical domain deep-dives
    ├── decisions/                    ← ADR-001..N — architectural decisions
    ├── runbooks/                     ← Azure / local DB operational procedures
    └── handover/                     ← role-handover checklists
```

---

## AI agents

AI assistants (Claude, Cursor, Copilot, etc.) are used heavily on this project. To avoid duplicating instructions per tool, we use a single agent-agnostic spec.

| File | Purpose |
|---|---|
| [`AGENTS.md`](AGENTS.md) | Single source of truth for AI agent guidance. Project structure, ground rules, memory system. |
| [`CLAUDE.md`](CLAUDE.md) | Thin pointer to `AGENTS.md` + Claude-specific style preferences. |

If you add a new AI tool to your workflow (Cursor, Cline, etc.), create a thin pointer file (e.g. `.cursor/rules/main.mdc`) that defers to `AGENTS.md` and only contains style preferences specific to that tool. Don't duplicate project facts — they belong in `AGENTS.md`.

Maintainers may also keep a local, git-excluded `memory/` folder for agent session
state. It is not required to build, install, or run the application.

---

## License

Academic project — Semester 4 SDA coursework.
