# UC-04 — Accept Custody — Implementation Plan

> **Historical plan — superseded.** UC-04 has been implemented, and its original unauthenticated/payload-trust assumptions no longer describe the system. See [areas/api.md](areas/api.md), [areas/auth.md](areas/auth.md), and [project-design.md](project-design.md) for the current bearer-session, principal-binding, canonical-payload, and signature-verification contracts.

This document is retained as implementation history. UC-04 was the first mutating UC after UC-03 and established the DAO-per-UC pattern later reused by UC-05 (Confirm Delivery) and UC-06 (Report Damage).

Read first: [architecture-debt.md](architecture-debt.md), [how-to-add-a-uc.md](how-to-add-a-uc.md), [areas/api.md](areas/api.md).

---

## Scope

A `COURIER` accepts custody of a `ShipmentAsset` from its current holder (initially the `SENDER`). Records a signed `CustodyTransferTransaction` on the chain and updates `ShipmentAsset.current_holder_public_key` + `current_status='IN_TRANSIT'`.

Domain class already exists: `com.alice.blockchain.CustodyTransferTransaction(assetId, fromPK, toPK, timestamp)`. `tx_type='CUSTODY_TRANSFER'`. `formatPayload() = "CUSTODY_TRANSFER|" + assetId + "|" + fromPK + "|" + toPK + "|" + timestamp`.

---

## Files to add

| Layer | New file | Notes |
|---|---|---|
| Desktop service | `src/alice/.../service/CustodyService.java` | Mirror `ShipmentService`. Build tx, sign with private key, call ApiClient. |
| Desktop API client | (extend) `src/alice/.../api/ApiClient.java` | Add `acceptCustody(CustodyTransferTransaction tx)`. Send `tx.formatPayload()` as `payload`. |
| API DTO | `alice-api/.../dto/CustodyRequest.java` | `record CustodyRequest(String assetId, String fromPK, String toPK, long timestamp, String signature, String payload) {}` |
| API controller | `alice-api/.../controller/CustodyController.java` | `@PostMapping("/api/shipments/custody/accept")`. Catch SQLException → 500, IllegalStateException → 409 (conflict, illegal state), IllegalArgumentException → 400. |
| API DAO | `alice-api/.../db/CustodyDAO.java` | The hard part — see "DAO contract" below. |
| ConsoleApp wiring | (extend) `src/alice/.../ui/ConsoleApp.java` | Add menu option for COURIER role + `doAcceptCustody(user)`. |
| Tests | `CustodyServiceTest.java` (unit), `CustodyControllerTest.java` (unit) | Match existing patterns. |

---

## DAO contract (the hard part)

`CustodyDAO.acceptCustody(...)` must do all of the following in **one JDBC transaction**:

1. **State guard** — read `current_status` and `current_holder_public_key` from `ShipmentAsset` `WITH (UPDLOCK, HOLDLOCK)` for the given `asset_id`.
2. **Reject** if:
   - asset not found → throw `IllegalArgumentException("Asset not found: ...")`
   - `current_status NOT IN ('CREATED', 'IN_TRANSIT')` → throw `IllegalStateException("Cannot accept custody from status X")`
   - `current_holder_public_key != fromPK` → throw `IllegalStateException("Caller is not current holder")`
3. **UPDATE** `ShipmentAsset SET current_holder_public_key = toPK, current_status = 'IN_TRANSIT', last_updated = SYSUTCDATETIME() WHERE asset_id = ?`
4. **Compute next block height** — same `MAX(block_height) WITH (UPDLOCK, HOLDLOCK)` pattern as `ShipmentDAO`.
5. **Validate and compute hashes:**
   - Rebuild the canonical `CUSTODY_TRANSFER|...` payload from the typed request fields and require an exact match with the submitted payload.
   - Verify the signature against that canonical payload and require the signed actor (`fromPK`) to match the authenticated bearer principal.
   - `tx_hash = sha256(canonicalPayload + signature)`.
   - `merkle_root = sha256(tx_hash)` (single-tx block).
   - `block_hash = sha256(height + prev_hash + merkle_root + block_timestamp)`.
6. **INSERT** Block → LedgerTransaction (with `payload_json = payload`) → CustodyRecord (`from_public_key`, `to_public_key`, `transfer_timestamp`, `signature`).
7. Commit. Roll back on any SQLException.

FK insert order: `Block` before `LedgerTransaction` (fk_tx_block). `LedgerTransaction` before `CustodyRecord` (fk_custody_tx → tx_id).

---

## State machine reference

```
ShipmentAsset.current_status transitions allowed by UC-04:
  CREATED     -> IN_TRANSIT   (sender hands off to courier)
  IN_TRANSIT  -> IN_TRANSIT   (courier-to-courier handoff)

Forbidden by UC-04:
  DELIVERED         -> *      (already complete)
  DELIVERED_DAMAGED -> *      (already complete)
  DAMAGED           -> *      (UC-06 may set this; treat as terminal here)
```

---

## Risks (in priority order)

### R1 — Forgetting the state guard
**Symptom:** UC-04 succeeds on a `DELIVERED` asset → chain says custody transferred AFTER delivery → integrity is meaningless.
**Mitigation:** Test must include "accept custody on DELIVERED → 409". Run BEFORE wiring ConsoleApp.

### R2 — Hash recompute drift between API and domain
**Symptom:** UC-11 reconstruction later returns TAMPERED on legitimate UC-04 rows.
**Current mitigation:** The API rebuilds the payload with the canonical domain format, requires an exact match with the submitted payload, verifies the signature, and hashes that validated canonical value. UC-03 and the other signed mutation endpoints follow the same rule.

### R3 — Multi-table txn leaks on partial failure
**Symptom:** Block + LedgerTransaction inserted, CustodyRecord fails → orphan ledger row.
**Mitigation:** `setAutoCommit(false)`, single try/catch wrapping all four mutations, `conn.rollback()` on any SQLException, `setAutoCommit(true)` in finally. Copy `ShipmentDAO` shape exactly.

### R4 — Signature and identity verification
**Resolved:** Signed mutation endpoints verify the signature over the canonical payload and require the signed actor to match the live authenticated bearer principal. The shared contract is documented in [areas/api.md](areas/api.md).

### R5 — Concurrent UC-04 calls on same asset
**Symptom:** Two couriers race to accept custody → both pass state guard before either UPDATEs.
**Mitigation:** `WITH (UPDLOCK, HOLDLOCK)` on the SELECT in step 1 holds a U-lock until commit, blocking the other transaction at its own SELECT. Test: spawn two threads against the same asset, expect exactly one success and one `IllegalStateException` from the loser (re-read after lock).

### R6 — Test mocking fragility
**Background:** `ShipmentServiceTest` extends `ApiClient` to mock; `ApiClient`'s static `HttpClient` init fails on some Windows configs (P1 #8). Same trap will hit `CustodyServiceTest`.
**Mitigation:** copy the `CapturingApiClient` pattern, accept the risk for UC-04. **Do not** invest in fixing P1 #8 mid-UC — separate session.

### R7 — Legacy `TransactionDAO` is a tempting copy-paste source
**Background:** `src/alice/.../db/TransactionDAO.java` already has subtype-insert logic for CUSTODY_TRANSFER. **Do not use it.** It uses `DBConnection.get()` (desktop-side legacy) and writes `TODO_MERKLE_ROOT`. Persistence belongs in `alice-api/.../db/CustodyDAO.java`. P1 #5 will eventually delete the legacy file.

### R8 — Seed identities are not interactive test accounts
**Current status:** Azure seed identities are suspended sample data and have no usable production credentials or signing keys.
**Mitigation:** End-to-end UC testing uses freshly registered users with real keypairs and bearer sessions.

---

## Test requirements (per testing-conventions)

### CustodyServiceTest (unit, mocked ApiClient)
- Happy path → captures tx, signature verifies via `CryptoUtil.verify(tx.formatPayload(), sig, fromPK)`
- Wrong private key → captured signature does NOT verify against fromPK
- API failure (mock returns false / throws) → exception bubbles
- Tampered payload → verification fails
- Two calls → distinct transaction IDs
- Determinism: `tx.formatPayload()` is identical on repeat

### CustodyControllerTest (unit, mocked DAO)
- 200 on happy path
- 400 on `IllegalArgumentException` from DAO (asset not found)
- 409 on `IllegalStateException` from DAO (illegal state)
- 500 on `SQLException`
- 500 on generic `RuntimeException`

### Manual smoke test (real path)
1. Register `courier1` (COURIER) via ConsoleApp.
2. Login as `sender1`, initiate shipment to `reciever1` → note `assetId`.
3. Logout, login as `courier1`.
4. Run `Accept Custody` with `assetId`, `fromPK = sender1's pk`.
5. Azure SQL query:
   ```sql
   SELECT current_status, current_holder_public_key FROM dbo.ShipmentAsset WHERE asset_id = '<id>';
   -- expect: IN_TRANSIT, courier1's pk

   SELECT tx_type, payload_json FROM dbo.LedgerTransaction WHERE asset_id = '<id>' ORDER BY tx_id DESC;
   -- expect: row with tx_type=CUSTODY_TRANSFER, payload_json starting with "CUSTODY_TRANSFER|<id>|<sender pk>|<courier pk>|<ts>"

   SELECT * FROM dbo.CustodyRecord WHERE asset_id = '<id>';
   -- expect: one row
   ```
6. Try Accept Custody again on same asset with wrong `fromPK` (sender1's pk, but holder is now courier1) → expect 409.

---

## Suggested order in the session

1. Read this doc + architecture-debt.md.
2. Add the API side first: DTO, Controller, DAO, controller test. Build `alice-api`, run controller test.
3. Add desktop side: CustodyService, ApiClient method, service test.
4. Wire ConsoleApp courier menu.
5. Push to main → wait for Actions → Azure SQL smoke test.
6. Update `docs/areas/api.md` with the new endpoint + state-guard contract.
7. Update `docs/project-design.md` UC status table: UC-04 → **Done (console + REST API)**.
8. Update `docs/areas/console-app.md` if changed.
9. Update `architecture-debt.md` if any P0/P1/P2 item changed status.

---

## What this UC unlocks

Once UC-04 lands cleanly with state guard + per-UC DAO + payload_json contract:
- **UC-05** Confirm Delivery: copy CustodyDAO → DeliveryDAO. New end states: DELIVERED / DELIVERED_DAMAGED. State guard: must come from IN_TRANSIT, caller must be `intended_receiver_public_key`.
- **UC-06** Report Damage: copy → DamageDAO. UPDATE sets `is_damaged=1` (and `current_status='DAMAGED'` if not yet delivered). Specialty table: `DamageAssessment`. Anyone in custody chain may report.

If UC-04 is messy, UC-05 and UC-06 inherit the mess. Take the hour to do UC-04 properly.
