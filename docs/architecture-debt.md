# Architecture Debt — A.L.I.C.E.

Snapshot of the architectural review run on 2026-05-06 before starting UC-04. Tracks what was fixed, what is still pending, and the rationale so future sessions don't re-litigate these.

The full review and root-cause analysis lived in conversation; this file keeps the structured outcome. See git log around 2026-05-06 for the actual code changes.

## 2026-07 Authentication Security Follow-up — Resolved

### Caller public key was accepted as authentication ✅

- **Was:** Protected routes trusted a client-selected public key in `callerPK` or
  `X-Caller-PK`. Because public keys are directory data, this permitted impersonation.
- **Done:** Login/registration now issue 256-bit opaque Base64URL bearer tokens.
  Spring Security authenticates every other route through the SHA-256 token hash in
  `AuthenticationSession` and a live `ACTIVE` user. Controllers receive
  `SessionPrincipal`; no caller identity parameter/header remains.
- **Invariant:** Signed mutation actor fields must equal the principal before DAO work.

### Unsalted SHA-256 password storage ✅

- **Was:** ADR-003 used fast, unsalted 64-character SHA-256 password hashes.
- **Done:** New passwords use standard BCrypt, are capped at 72 UTF-8 bytes, and use
  `Users.password_hash VARCHAR(255)`. Successful legacy SHA-256 logins upgrade
  immediately to an adaptive BCrypt representation; a versioned `{bcrypt-sha256}`
  form preserves historical passwords beyond BCrypt's input limit. ADR-003 remains
  a superseded historical decision; ADR-004 is current.

### `AuthenticationSession` was only a dormant audit table ✅

- **Was:** Desktop static fields were the only session state and the API issued no
  credential for subsequent requests.
- **Done:** Active rows contain only a token hash plus a 12-hour absolute expiry;
  logout revokes them. The desktop keeps the raw token only in process memory and
  clears it on logout, expiry, or protected `401`.

---

## P0 — Resolved

These were architectural blockers that would have made UC-04..UC-12 hollow or impossible.

### P0 #1 — Public key truncation broke ECDSA verification ✅
- **Was:** `Users.public_key VARCHAR(130)` + `AuthService.register` truncated 182-char DER to 130 → stored key undecodable → `CryptoUtil.verify(payload, sig, storedPK)` always fails.
- **Done:** Widened all 18 `*_public_key` columns to `VARCHAR(200)` (18-char margin). Dropped `substring(0, 130)` in alice-api `AuthService.register`. Regression-pinned at 182 chars by [`CryptoUtilTest.publicKeyToHex_secp256r1_x509Der_hexLengthIs182`](../src/alice/src/test/java/com/alice/blockchain/CryptoUtilTest.java).
- **Verified:** Real registrations now write 182-char DER keys; smoke shipment confirmed end-to-end.
- **Commit:** [`1e3741a`](https://github.com/OmarNiazi/A.L.I.C.E/commit/1e3741a)

### P0 #3 — UC-11 chain reconstruction had no payload source ✅
- **Was:** API recomputed `payload = "GENESIS|..."` per UC. UC-11 hash recompute would have needed per-type payload formatters duplicated on the API side, drifting from `com.alice.blockchain` domain. `DamageReportTransaction` made it worse — `formatPayload` hashes `damage_description`, but the DAMAGE table stores plain text → no path to recompute `tx_hash` post-hoc.
- **Done:** Client sends `tx.formatPayload()` in the request, and the API persists the
  validated value in `LedgerTransaction.payload_json`. Before hashing or mutation,
  the API rebuilds the canonical payload from typed fields, requires an exact match,
  verifies its signature, and binds the signed actor to `SessionPrincipal`. UC-11
  reads `payload_json + signature` and recomputes `tx_hash`, regardless of UC.
- **Commit:** [`b31e7ba`](https://github.com/OmarNiazi/A.L.I.C.E/commit/b31e7ba)

### P0 #4 — Block timestamp vs tx timestamp split (documented) ✅
- **Was:** API uses `System.currentTimeMillis()` for `block_timestamp`; client signs `tx_timestamp`. Two separate values mixed easily during UC-11 implementation.
- **Done:** Documented the split in [docs/areas/api.md](areas/api.md). `block_timestamp` and `tx_timestamp` are distinct columns; UC-11 must read both.

### P0 #2 — ShipmentDAO single-shot pattern (deferred to UC-04) ⚠
- **Status:** Not addressed in code yet. UC-04 will set the precedent: per-UC DAO (recommended: `CustodyDAO`, `DeliveryDAO`, `DamageDAO`) with a state-check helper that holds `WITH (UPDLOCK)` on `ShipmentAsset` and rejects illegal transitions before insert.
- **Action:** When implementing UC-04, choose the per-UC-DAO pattern, then UC-05/UC-06 follow the same shape. Avoid extending `ShipmentDAO` into a mega-class.

---

## P1 — Pending (do before too many UCs land)

### P1 #5 — Legacy desktop DAOs are dead but still compile ⚠
- **Files:** [src/alice/.../db/BlockDAO.java](../src/alice/src/main/java/com/alice/db/BlockDAO.java), [ShipmentAssetDAO.java](../src/alice/src/main/java/com/alice/db/ShipmentAssetDAO.java), [TransactionDAO.java](../src/alice/src/main/java/com/alice/db/TransactionDAO.java), [UserDAO.java](../src/alice/src/main/java/com/alice/db/UserDAO.java), [DBTest.java](../src/alice/src/main/java/com/alice/db/DBTest.java).
- **Problem:** Not called by any production path. `BlockDAO` writes literal `"TODO_MERKLE_ROOT"` → if copy-pasted, silent chain corruption. `TransactionDAO.getByBlockHeight` reconstructs `InitiateTransaction` with `"{}"` metadata → hash mismatch.
- **Fix:** Delete all five. Keep `DBConnection` only for `DatabaseIntegrationTest` cleanup.

### P1 #6 — ShipmentService dead imports / TODO comments ⚠
- **File:** [src/alice/.../service/ShipmentService.java](../src/alice/src/main/java/com/alice/service/ShipmentService.java).
- **Problem:** Imports `Block`, `Blockchain` but never uses them. TODO comment says "ApiClient needs a way to POST blocks" — already done.
- **Fix:** Strip dead imports and stale comment. Service becomes the canonical template for UC-04..UC-06.

### P1 #7 — `ApiClient.initiateShipment` has dead `if (success)` branch ⚠
- **Problem:** Returns `boolean`, but throws on non-200 → `if (success)` in `ShipmentService` is unreachable on failure.
- **Fix:** Standardize: `void` return + throw on failure (matches `login`/`register` style). Update `ShipmentServiceTest.CapturingApiClient` accordingly.

### P1 #8 — Test mocking via `extends ApiClient` is fragile ⚠
- **Problem:** `ShipmentServiceTest.CapturingApiClient extends ApiClient` overrides one method. Each new method on `ApiClient` (UC-04..UC-12 = +7 methods) requires another override or NPE in tests. Also: `ApiClient`'s static `HttpClient.newBuilder().build()` runs at class load — fails on machines that can't open a loopback selector (sandbox or some Windows configs).
- **Fix:** Extract `ApiClient` to interface (or use Mockito). Lazy-init the `HttpClient` static field as a side benefit.

### P1 #9 — `DAMAGE_REPORT` vs `DAMAGE_FLAG` doc drift ⚠
- **File:** [docs/project-design.md](project-design.md) class diagram still labels `DamageReportTx` with type `DAMAGE_REPORT`. Code + DB constraint use `DAMAGE_FLAG`.
- **Fix:** Update the class diagram label to match.

### P1 #10 — Curve doc drift in ADR ⚠
- **File:** [docs/decisions/ADR-002-hybrid-auth-password-plus-keypair.md](decisions/ADR-002-hybrid-auth-password-plus-keypair.md) line 15 still says `secp256k1`. Code is `secp256r1`.
- **Fix:** Add an "Amendment" section to the ADR noting the curve change rationale (JDK SunEC support).

---

## P2 — Track but do not fix preemptively

These are correctness debt or design-completeness items that should land alongside the relevant UC, not before.

### P2 #11 — No API-side signature verification ✅ Resolved
Mutation controllers require signer = authenticated principal; DAOs rebuild the
canonical payload and verify the ECDSA signature before mutation.

### P2 #12 — No API role gating ✅ Resolved
Protected routes use a live `SessionPrincipal`; controllers/DAOs enforce role,
account status and shipment-party rules. `401` and `403` are distinct.

### P2 #13 — `usernameExists` then `register` race window
Acceptable. Unique constraint on `username` will catch it; just translate `SQLException` → 400.

### P2 #14 — `@Autowired` field injection inconsistent with constructor injection
Cosmetic. Standardize whenever the file is next touched.

### P2 #15 — `ShipmentRequest.timestamp` not validated
No replay protection or skew check. Acceptable for student scope.

### P2 #16 — `Blockchain` domain class has no production caller
Only used by `BlockchainTest`. UC-11 will need a `BlockchainLoader` that joins `LedgerTransaction` + `Block` + `ShipmentAsset` (+ `DamageAssessment`) and rebuilds `Block` objects. Plan a dedicated session for UC-11.

---

## Maintenance

When you fix a P1/P2 item, move it to a new "Resolved" subsection here (don't delete) so future sessions can see what changed and why. Keep the rationale.
