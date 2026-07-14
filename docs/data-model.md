# Data Model

Readable reference for the database schema. The authoritative source is [`database/alice_database_setup_azure.sql`](../database/alice_database_setup_azure.sql) — if this doc and the SQL ever disagree, the SQL wins. File a fix on the doc.

The schema is grouped into **3 layers**:

| Layer | Purpose | Tables |
|---|---|---|
| 1 — Chain mirror | Append-only projection of the blockchain | `Block`, `LedgerTransaction`, `ShipmentAsset`, `CustodyRecord`, `DeliveryReceipt`, `DamageAssessment` |
| 2 — Users & identity | Account info, address book | `Users`, `IdentityAlias` |
| 3 — Operational | Sessions, audit logs | `AuthenticationSession`, `IntegrityCheckLog` |

---

## Layer 1 — Chain Mirror

> **Append-only.** Source of truth is the blockchain object in memory; this layer is a query-optimised projection. Rule: never `UPDATE` or `DELETE` here, except `ShipmentAsset.current_*` columns which track latest state.

### `Block`
The chain. One row per mined block.

| Column | Type | Notes |
|---|---|---|
| `block_height` | `INT PK` | 0 is genesis |
| `block_hash` | `CHAR(64) UNIQUE` | SHA-256 hex; matches `Block.computeHash()` |
| `previous_hash` | `CHAR(64)` | Links to previous block's `block_hash`. `'0'.repeat(64)` for genesis. |
| `merkle_root` | `CHAR(64)` | Optional; computed across all txs in block |
| `block_timestamp` | `DATETIME2(3)` | Wall-clock at mining |
| `nonce` | `BIGINT` | Reserved for proof-of-work; currently null |
| `miner_public_key` | `VARCHAR(200)` | Miner identity; currently null |
| `transaction_count` | `INT` | Denormalised count |
| `synced_at` | `DATETIME2(3)` | When this row was inserted |

Index: `ix_block_previoushash` on `previous_hash`.

### `ShipmentAsset`
The thing being shipped. Identified by UUID.

| Column | Type | Notes |
|---|---|---|
| `asset_id` | `UNIQUEIDENTIFIER PK` | UUID |
| `sender_public_key` | `VARCHAR(200)` | Original sender |
| `intended_receiver_public_key` | `VARCHAR(200)` | Intended recipient |
| `metadata_json` | `NVARCHAR(MAX)` | Free-form: weight, dimensions, fragility, etc. |
| `current_holder_public_key` | `VARCHAR(200)` | Mutable; updated on custody transfer |
| `current_status` | `VARCHAR(20)` | Mutable; one of `CREATED`, `IN_TRANSIT`, `DELIVERED`, `DAMAGED`, `DELIVERED_DAMAGED` |
| `is_damaged` | `BIT` | Mutable; set by damage report |
| `genesis_timestamp` | `DATETIME2(3)` | When the asset was created |
| `last_updated` | `DATETIME2(3)` | Touched on every state change |

Indexes: holder, status, sender, receiver.

### `LedgerTransaction`
One row per signed transaction in any block.

| Column | Type | Notes |
|---|---|---|
| `tx_id` | `BIGINT IDENTITY PK` | Synthetic |
| `tx_hash` | `CHAR(64) UNIQUE` | SHA-256(payload + signature) |
| `block_height` | `INT FK→Block` | Which block contains this tx |
| `sequence_in_block` | `INT` | Position within the block |
| `asset_id` | `UNIQUEIDENTIFIER FK→ShipmentAsset` | Which asset this tx affects |
| `tx_type` | `VARCHAR(20)` | One of `GENESIS`, `CUSTODY_TRANSFER`, `DELIVERY`, `DAMAGE_FLAG` |
| `sender_public_key` | `VARCHAR(200)` | Tx author (for custody this is the *from*) |
| `receiver_public_key` | `VARCHAR(200)` | Optional |
| `signature` | `VARCHAR(512)` | EC-DSA hex signature of `formatPayload()` |
| `tx_timestamp` | `DATETIME2(3)` | Transaction time |
| `payload_json` | `NVARCHAR(MAX)` | Raw signed payload (`tx.formatPayload()`); used by UC-11 to recompute `tx_hash` without per-UC payload formatters in the API. |

Constraints: `chk_tx_type` enforces the four types; `uq_tx_blockseq` prevents duplicate (block, sequence) pairs.

Subtype tables (each `1:1` with a `LedgerTransaction` row by `tx_id`):

- **`CustodyRecord`** — `from_public_key`, `to_public_key`, `transfer_timestamp`, `signature`
- **`DeliveryReceipt`** — `receiver_public_key`, `delivery_status` (`DELIVERED` | `DELIVERED_DAMAGED`), `final_signature`, `delivered_at`. Unique on `asset_id`: an asset has at most one delivery.
- **`DamageAssessment`** — `reported_by_public_key`, `damage_description`, `reported_at`

---

## Layer 2 — Users & Identity

### `Users`
Registered participants. Public key is the primary key.

| Column | Type | Notes |
|---|---|---|
| `public_key` | `VARCHAR(200) PK` | EC public key, hex-encoded X.509 DER (secp256r1, 182 chars). 18 chars margin. |
| `username` | `NVARCHAR(50) UNIQUE` | Login handle |
| `password_hash` | `VARCHAR(255)` | Standard BCrypt for new passwords; legacy 64-char SHA-256 values upgrade after successful login to standard BCrypt or versioned `{bcrypt-sha256}` compatibility for historical inputs beyond BCrypt's 72-byte limit. See ADR-004. |
| `friendly_name` | `NVARCHAR(100)` | Display name |
| `role` | `VARCHAR(20)` | One of `ADMIN`, `SENDER`, `COURIER`, `RECEIVER` (`chk_role`) |
| `account_status` | `VARCHAR(20)` | One of `ACTIVE`, `SUSPENDED` (`chk_account_status`) |
| `created_at` | `DATETIME2(3)` | Registration time |

Indexes: `ix_users_role`, `ix_users_status`.

> Schema deviation from the original design: `username`, `password_hash`, and `account_status` were added during implementation. See [ADR-002](decisions/ADR-002-hybrid-auth-password-plus-keypair.md).

### `IdentityAlias`
Per-user address book entries — friendly names for other people's public keys.

| Column | Type | Notes |
|---|---|---|
| `alias_id` | `INT IDENTITY PK` | Synthetic |
| `owner_pk` | `VARCHAR(200) FK→Users` | Who owns this alias entry |
| `friendly_name` | `NVARCHAR(100)` | "Mom", "Office", etc. |
| `mapped_public_key` | `VARCHAR(200)` | The public key being aliased |
| `notes` | `NVARCHAR(500)` | Optional |
| `created_at` | `DATETIME2(3)` | When the alias was added |

Unique constraint: `(owner_pk, mapped_public_key)` — one alias per (owner, target) pair.

Used by UC-11.

---

## Layer 3 — Operational

### `AuthenticationSession`
Revocable bearer sessions and login audit data. The raw access token is never stored.

| Column | Type | Notes |
|---|---|---|
| `session_id` | `UNIQUEIDENTIFIER PK` | Auto-generated |
| `public_key` | `VARCHAR(200) FK→Users` | Who is logged in |
| `role` | `VARCHAR(20)` | Login-time snapshot for audit; authorization uses the live `Users.role` |
| `token_hash` | `CHAR(64)` NULL | SHA-256 of the opaque bearer token; null only for inactive legacy/audit rows |
| `login_time` | `DATETIME2(3)` | Auto |
| `expires_at` | `DATETIME2(3)` NULL | Twelve-hour absolute expiry for active bearer sessions |
| `logout_time` | `DATETIME2(3)` NULL | Set on logout |
| `is_active` | `BIT` | `1` until logout/revocation; active rows require token hash and expiry |
| `ip_address` | `VARCHAR(45)` | Optional |

`SessionService` creates a row at login/registration, and
`AuthenticationSessionDAO` resolves/revokes it. Authentication hashes the presented
token and joins the current `Users` row, requiring an unexpired active session and an
`ACTIVE` account. The filtered unique index `uq_session_token_hash` prevents duplicate
non-null token hashes; `chk_active_session_token` prevents active rows without both a
token hash and expiry.

### `IntegrityCheckLog`
UC-11 results.

| Column | Type | Notes |
|---|---|---|
| `check_id` | `BIGINT IDENTITY PK` | |
| `performed_at` | `DATETIME2(3)` | Auto |
| `performed_by_public_key` | `VARCHAR(200)` | Optional |
| `blocks_checked` | `INT` | |
| `result` | `VARCHAR(20)` | `INTACT` / `TAMPERED` / `INCOMPLETE` (`chk_integrity_result`) |
| `mismatched_block_height` | `INT` | If `TAMPERED` |
| `notes` | `NVARCHAR(500)` | |

---

## Views

### `vw_AssetCurrentStatus`
`ShipmentAsset` joined with `Users` on holder/sender/receiver public keys. Adds `holder_name`, `sender_name`, `receiver_name`. Use for UC-09 (asset status display).

### `vw_AssetAuditTrail`
`LedgerTransaction` joined with `Block` and `Users` on sender/receiver. Use for UC-10 (audit trail).

---

## Stored procedures

| Proc | Used by | What it returns |
|---|---|---|
| `sp_LoginUser(@username, @password_hash)` | Legacy/direct DAO compatibility | One active `Users` row when an already-encoded hash matches. API login now fetches by username and verifies standard BCrypt, versioned adaptive BCrypt, or legacy SHA-256 in `AuthService`. |
| `sp_GetUser(@public_key)` | UC-12, future | One `Users` row |
| `sp_GetAllUsers` | UC-12 | All users with role and account status |
| `sp_GetAssetStatus(@asset_id)` | UC-09 | One `vw_AssetCurrentStatus` row |
| `sp_GetAssetTrail(@asset_id)` | UC-10 | All txs for the asset, ordered |
| `sp_GetMyAssets(@public_key)` | Dashboard, future | All assets currently held by the given pk |

---

## FK dependency graph (for cleanup ordering)

When wiping the DB by hand or in test cleanup, delete in this order:

```
IntegrityCheckLog          (no FKs from elsewhere)
AuthenticationSession      → Users
DamageAssessment           → LedgerTransaction, ShipmentAsset
DeliveryReceipt            → LedgerTransaction, ShipmentAsset
CustodyRecord              → LedgerTransaction, ShipmentAsset
LedgerTransaction          → Block, ShipmentAsset
Block
ShipmentAsset
IdentityAlias              → Users
Users
```

This is the order used in [`alice_seed_data_azure.sql`](../database/alice_seed_data_azure.sql) and in [`DatabaseIntegrationTest.setupDatabase()`](../src/alice/src/test/java/com/alice/db/DatabaseIntegrationTest.java).

---

## Mapping: Java domain ↔ DB tables

| Java class | DB table | DAO |
|---|---|---|
| `User` | `Users` | `UserDAO` |
| `ShipmentAsset` | `ShipmentAsset` | `ShipmentAssetDAO` |
| `Block` | `Block` | `BlockDAO` |
| `Transaction` (abstract) | `LedgerTransaction` + subtype table | `TransactionDAO` |
| `InitiateTransaction` | `LedgerTransaction` (`GENESIS`) | `TransactionDAO` |
| `CustodyTransferTransaction` | `LedgerTransaction` + `CustodyRecord` | `TransactionDAO` |
| `DeliveryTransaction` | `LedgerTransaction` + `DeliveryReceipt` | `TransactionDAO` |
| `DamageReportTransaction` | `LedgerTransaction` + `DamageAssessment` | `TransactionDAO` |
| `IdentityAlias` | `IdentityAlias` | not yet implemented |
| `SessionPrincipal` / `SessionService` | `AuthenticationSession` | `AuthenticationSessionDAO` |
| `Blockchain` (in-memory list) | reconstructed from `Block` + `LedgerTransaction` | `BlockDAO.getByBlockHeight()` etc. |
