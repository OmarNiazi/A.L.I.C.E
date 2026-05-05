# Coding Conventions

Concise reference for "where does this code go and what should it look like." Most of the structural rules come from the 5-layer architecture in [project-design.md](project-design.md). This file fills in the operational details.

---

## Where new code goes

| You're adding... | Put it in |
|---|---|
| A new domain object (e.g. `Receipt`) | `com.alice.model` if it's a plain POJO; `com.alice.blockchain` if it participates in chain hashing |
| A new transaction type | `com.alice.blockchain` — extend `Transaction`, add a subtype |
| A new DB table mapping | `com.alice.db` — new DAO class, one per table |
| Business logic for a UC | `com.alice.service` — one service per UC family (e.g. `ShipmentService`, `CustodyService`) |
| A new screen | `com.alice.ui` — new `*Controller` + `.fxml` in `resources/fxml/` |
| A reusable utility (crypto, time, formatting) | `com.alice.blockchain` if crypto; otherwise create a new package only if it has 3+ classes |

**One class per file.** No exceptions.

**Never** import `javafx.*` in `com.alice.service`, `com.alice.db`, `com.alice.model`, or `com.alice.blockchain`. Those layers must stay UI-agnostic so the console runner and the JavaFX app can both use them.

**Never** import `com.alice.ui` from any other package. UI depends on services; services do not depend on UI.

---

## Naming

| Thing | Convention | Example |
|---|---|---|
| Classes | `PascalCase` | `AuthService` |
| Methods | `camelCase`, verb-first | `getCurrentUser`, `signTransaction` |
| Constants | `UPPER_SNAKE` | `GENESIS_PREV_HASH` |
| Test methods | `methodName_scenario_expectedOutcome` | `login_wrongPassword_returnsNull` |
| FXML files | `snake_case.fxml` | `register.fxml`, `admin_dashboard.fxml` |
| DB tables | `PascalCase` | `ShipmentAsset` |
| DB columns | `snake_case` | `current_holder_public_key` |
| ADR files | `ADR-NNN-kebab-title.md` | `ADR-002-hybrid-auth-password-plus-keypair.md` |

---

## Error handling

- **Service layer** throws checked exceptions — `SQLException` for DB issues, `IllegalArgumentException` for invalid input. Don't catch and swallow. Let them propagate to the caller.
- **Controllers / `ConsoleApp`** are the boundary — they catch and turn exceptions into user-friendly messages.
- **Don't validate at every layer.** Validate at the boundary (controller / `ConsoleApp`) and trust the service layer was given valid input. Re-validating defensively across layers is dead code.
- **Never** swallow `Exception` silently. Either handle it specifically or rethrow.

```java
// Good — controller catches and shows a message
try {
    User u = authService.login(username, password);
    if (u == null) showError("Invalid credentials");
} catch (SQLException e) {
    showError("Connection failed: " + e.getMessage());
}

// Bad — service catching and returning null hides the bug
try { return userDAO.login(...); } catch (SQLException e) { return null; }
```

---

## Comments

Default to **no comments**. Code is read more often than it's written; well-named identifiers do most of the explaining.

Add a comment **only** when the *why* is non-obvious — a hidden constraint, a subtle invariant, a workaround for a specific bug. A comment that just describes what the next line does is noise.

```java
// Good — explains the why
// Hold update lock until commit so no concurrent writer reads the same MAX(block_height)
"SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block WITH (UPDLOCK, HOLDLOCK)"

// Bad — restates the code
// Loop through all transactions
for (Transaction tx : transactions) { ... }
```

Never reference the current commit, PR number, or task ("added for issue #42") — that belongs in the commit message.

---

## DB access

- **All SQL goes through DAOs.** No DAO calls from controllers; no raw `PreparedStatement` outside `com.alice.db`.
- **Use `try-with-resources`** for `Connection`, `Statement`, `ResultSet`. The DBConnection singleton handles connection lifecycle, but statements and result sets must close.
- **Never `Class.forName(...)`** — the JDBC 4.0 driver registers itself automatically. (`mssql-jdbc 12.6` is JDBC 4.3.)
- **Parameterise queries.** Always `PreparedStatement.setString()`. Never concatenate values into SQL strings.
- **Stored procs** are called via `CallableStatement` with `{call sp_X(?, ?)}` syntax (see `UserDAO.login()`).

---

## Tests

See [src/alice/src/test/java/CLAUDE.md](../src/alice/src/test/java/CLAUDE.md) — that is the canonical conventions file. Highlights:

- One test class per production class.
- Method naming: `methodName_scenario_expectedOutcome`.
- **Prime directive:** if a test fails, fix the code — never weaken the test.
- Integration tests (DB-touching) are tagged `@Tag("integration")` and extend `DatabaseIntegrationTest`.
- Never share mutable state across tests via `@BeforeAll`.
- Don't assert `!= null` as the only assertion.

---

## Commit messages

Format: short imperative sentence, lowercase, no trailing period. Optional scope prefix matching the area.

```
feat(blockchain): add DamageReportTransaction subtype
fix(db): handle FK violation in user delete cascade
chore(docs): update troubleshooting for Azure auto-pause
test(service): add AuthService integration tests
```

Scopes: `blockchain`, `db`, `service`, `ui`, `docs`, `test`, `chore`.

**Never include AI co-author lines.** Sole authorship for academic attribution.

---

## Branching & PRs

Currently a 3-person team committing directly to `main` is fine for this project's scale. If we move to PRs:

- Branch name: `<initials>/<short-description>` — e.g. `on/add-shipment-service`
- One feature per branch
- Squash-merge to `main`

---

## When something feels wrong

Don't pile on workarounds. If you find yourself adding a third null-check or a special case, step back and ask whether the design is wrong. Open an ADR if the call is non-trivial.

If a test is hard to set up, that usually means the code under test has a coupling problem — fix the code, not the test.
