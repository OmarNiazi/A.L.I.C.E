# ADR-003: SHA-256 for Password Hashing

**Date:** 2026-05-04
**Status:** Superseded by [ADR-004](ADR-004-server-issued-bearer-sessions-and-bcrypt.md)
**Owner:** Omar Niazi
**Module/Area:** Authentication

## Context
User passwords must be stored securely in the database. A hashing algorithm must be chosen that is available without adding new dependencies and is sufficient for the project scope.

## Decision
Use SHA-256 via `java.security.MessageDigest` (built into the JDK). Hash is stored as a lowercase 64-character hex string in `Users.password_hash VARCHAR(64)`.

Implementation in `CryptoUtil.sha256(String input)`.

The same algorithm is used in the seed data via SQL Server's `HASHBYTES('SHA2_256', ...)` — both produce identical output for the same input string.

## Justification
SHA-256 is available in the JDK with no external dependency. For a semester project with a controlled user base, it is sufficient. Adding bcrypt would require a new Maven dependency (e.g. jBCrypt) and is overkill for this scope.

## Alternatives Considered
| Alternative | Why rejected |
|---|---|
| bcrypt | Correct production choice but requires extra dependency; overkill for semester scope |
| MD5 | Cryptographically broken |
| Plaintext | Completely insecure |
| PBKDF2 | Available in JDK but unnecessarily complex for this scope |

## Consequences
- **Easier:** No extra dependency; seed data hashes can be generated directly in SQL using `HASHBYTES`
- **Harder:** SHA-256 without a salt is vulnerable to rainbow table attacks — acceptable for a semester project but not for production
- **Future:** If the project is extended, replace with bcrypt or PBKDF2 with per-user salt
