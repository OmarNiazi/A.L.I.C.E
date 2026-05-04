# AGENTS.md

This file provides guidance to AI agents and automated tools when working with code in this repository.

## Project

**A.L.I.C.E.** (Asset Ledger and Identity Chain for Enterprises) — a blockchain-based shipment tracking desktop application. Java implementation is in progress; all design artifacts are complete. See [project-design.md](docs/project-design.md) for the full architecture reference.

**Team:** 3-person project (all 3 are Admins in the system)
**Repository:** https://github.com/OmarNiazi/A.L.I.C.E
**Deployment model:** Central SQL Server hosted on one machine; all users (admins + regular users) connect to it over the internet. Role-based access enforced in controllers — Admins see all views, regular users (Sender/Courier/Receiver) see only their relevant UCs.

---

## Tech Stack
- **Language:** Java 21
- **UI:** JavaFX 21 (FXML + CSS)
- **Build:** Maven (`src/alice/pom.xml`)
- **Database:** SQL Server Express — instance `LENOVO-LEGION\SQLEXPRESS`, DB `ALICE_Database`
- **DB Driver:** mssql-jdbc 12.6
- **Architecture:** 5-layer Model
- **Design Patterns:** GRASP, GoF

## How to Run
**Always via Maven — never IntelliJ's green play button.**
```
cd src/alice
mvn javafx:run
```
Or use the IntelliJ Maven panel → Plugins → javafx → javafx:run.
Direct run gives: `Error: JavaFX runtime components are missing`

## Package Structure
```
com.alice.db/         ← DBConnection (singleton), DAOs
com.alice.blockchain/ ← CryptoUtil (SHA-256, EC key pairs)
com.alice.model/      ← Plain Java objects (User, ...)
com.alice.service/    ← Business logic (AuthService, ...)
com.alice.ui/         ← JavaFX controllers + App.java
resources/fxml/       ← One .fxml per screen
resources/css/        ← styles.css (single shared dark theme)
```

## DB Connection
Service account: `alice_app` / `REPLACE_WITH_LOCAL_PASSWORD` — hardcoded in `DBConnection.java`.
To be moved to `config.properties` before packaging as installer.
See `docs/areas/database.md` for full setup details and known blockers.

---

## Repository & Memory Structure

We use a "Master Map" memory system. 

```
A.L.I.C.E/
├── AGENTS.md                      ← you are here
├── memory/
│   ├── index.md                   ← master map of all knowledge artifacts
│   ├── project-state.md           ← live state: focus, open questions, blockers (last 5 sessions)
│   ├── session-log.md             ← full session history, infinite YAML stack
│   └── team.md                    ← members, ownership, roles
├── docs/
│   ├── project-design.md          ← core architecture reference
│   ├── areas/                     ← domain deep-dives, one file per topic
│   └── decisions/                 ← Architecture Decision Records (ADRs)
│       └── ADR-000-template.md
├── src/                           ← Java implementation
├── .claude/commands/              ← slash commands (/begin, /handoff, /adr, etc.)
|
├── ALICE-Public-Repository/       [git-excluded] Public-facing repo copy
├── Deliverables/                  [git-excluded] All design deliverables
└── Internal-Docs/                 [git-excluded] Prompts, scripts, session logs
```

---

## Ground Rules

- **Single Source of Truth:** The `docs/project-design.md` file is the authoritative design source. Before implementing any class or method, consult this document.
- **Git Metadata:** Only include human team members as collaborators in commit messages or any other git metadata. AI agents and automated tools should not be credited as collaborators or authors.
- **Decision Records:** Every significant architectural or library choice is captured in `docs/decisions/` as a numbered ADR.
- **Index Integrity:** `memory/index.md` is the authoritative map of all knowledge artifacts. Any file created or renamed must be registered there before session handoff.

---

## AI Persistent Memory System

All AI agents assisting in this repository **must** interface with the `memory/` system:

1.  **Read on Initialization:** Start by reading `memory/index.md` and `memory/project-state.md` to establish context. If you support slash commands, you can emulate the `/begin` workflow to initialize your session parameters.
2.  **Update on Completion:** At the end of a session, you must record a new YAML entry in `memory/session-log.md` and update `memory/project-state.md`. If you support slash commands, emulate the `/handoff` workflow.
3.  **Log Decisions:** Use the `docs/decisions/` folder for architectural choices (`/adr` command workflow equivalent).
