# ADR-001: Two-Layer Authentication Architecture

**Date:** 2026-05-04
**Status:** Accepted
**Owner:** Omar Niazi
**Module/Area:** Authentication / Database

## Context
The app needs to connect to a central SQL Server and authenticate end users. Two separate concerns needed to be resolved: (1) how does the Java app open a database connection, and (2) how does an end user prove their identity.

## Decision
Use two completely separate authentication layers:

- **Layer 1 — App service account:** The Java app always connects to SQL Server using a single dedicated SQL login (`alice_app`). This is invisible to the end user. The credential is stored in `DBConnection.java` (to be moved to `config.properties` before packaging).
- **Layer 2 — User login:** End users authenticate with username + password checked against the `Users` table. This is handled entirely in Java (`AuthService`, `UserDAO`) and has nothing to do with SQL Server logins.

## Justification
Conflating the two layers (e.g. one SQL login per user) would require creating/deleting SQL Server logins at runtime, granting sysadmin-level operations to the app, and managing SQL credentials per user. A single service account is the standard pattern for desktop apps with a central database.

## Alternatives Considered
| Alternative | Why rejected |
|---|---|
| One SQL login per user | Requires runtime sysadmin ops; impractical for installer distribution |
| Windows Authentication (Integrated Security) | Requires every client machine's Windows user to have SQL Server access; breaks remote deployment |
| No DB auth (trust network) | Insecure; unacceptable for any multi-user system |

## Consequences
- **Easier:** Simple deployment — one credential in one config file; no per-user SQL setup
- **Easier:** Role-based access is enforced purely in Java controllers, not in SQL permissions
- **Harder:** The service account credential must be protected in the config file (not committed to git in plaintext for production)
- **Note:** `config.properties` externalisation of the DB credential is planned but not yet done — currently hardcoded in `DBConnection.java`
