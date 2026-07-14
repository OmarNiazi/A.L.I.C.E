# A.L.I.C.E. — Project Design Reference

Architecture and design reference for the Java implementation. Source `.puml` diagrams are in `Deliverables/Deliverable5/`.

---

## Deployment Model

A.L.I.C.E. is a delivery management company application. One Azure SQL Database is the central source of truth. Desktop clients do **not** connect to Azure SQL directly for new features; they call the `alice-api` REST API, and the API owns JDBC access to Azure SQL.

The desktop defaults to the production App Service URL. Set JVM property
`alice.api.baseUrl` or environment variable `ALICE_API_BASE_URL` (in that precedence
order) to target a local/staging API without editing source.

```
   Desktop / ConsoleApp
   (JavaFX app or text runner)
            │ HTTPS
            ▼
   alice-api REST API
   (Azure App Service)
            │ JDBC
            ▼
   Azure SQL Database
   ALICE_Database
```

**Roles:**

| Role | Who | UC Access |
|---|---|---|
| `ADMIN` | 3 developers | Full administrative access; an ACTIVE admin is also accepted by operational sender/courier/receiver workflows where explicitly documented |
| `SENDER` | Company staff | UC-03, UC-09, UC-10 |
| `COURIER` | Delivery personnel | UC-04, UC-06, UC-09, UC-10 |
| `RECEIVER` | Recipients | UC-05, UC-06, UC-09, UC-10 |

Role and account status are stored in `Users` and loaded/validated at the relevant
boundary. Self-registration creates only SENDER, COURIER, or RECEIVER accounts;
ADMIN is assigned by an existing administrator. Operational APIs revalidate role,
ACTIVE status, shipment relationship, and state instead of trusting GUI visibility.

**Effect on P2P / NetworkService:** Because all clients share one central database, node-to-node sync (UC-07) and block broadcasting via `NetworkService` are not required for the base implementation. `NetworkService` is retained in the design for architectural completeness but is low priority for the initial build.

---

## Five-Layer Architecture

| Layer | Java Package | Role |
|---|---|---|
| Actor | — | User, Courier, Receiver, Admin (external to system) |
| Controller / UI | `com.alice.ui` | JavaFX controllers — one per screen; handle user events and navigate scenes |
| Service | `com.alice.service` | Business logic and orchestration (AuthService, ShipmentService, …) |
| Domain / Model | `com.alice.model` + `com.alice.blockchain` | Core business objects (User, ShipmentAsset, Block, …) and crypto utilities |
| Infrastructure | `com.alice.db` | Database access — DBConnection singleton + DAO classes |
| External | — | SQL Server (central DB), NTP Server, Peer Nodes (outside system boundary) |

---

## Implementation Status

| UC | Name | Status |
|---|---|---|
| UC-01 | Generate Cryptographic Wallet | **Done via registration** — API generates the key pair; GUI displays it and requires encrypted local/manual backup handling |
| UC-02 | Authenticate Session | **Done** — BCrypt/legacy-upgrade login, 12-hour opaque bearer session, protected-route principal, revocable logout |
| UC-03 | Initiate Shipment | **Done (GUI + console + REST API)** — active SENDER/ADMIN signs; API requires a distinct active RECEIVER/ADMIN, then persists shipment, block and ledger row |
| UC-04 | Accept Custody | **Done (GUI + console + REST API)** — active COURIER/ADMIN context and recipient validation; distinct parties/current-holder/state guards; signed transfer persists Block/LedgerTransaction/CustodyRecord |
| UC-05 | Confirm Delivery | **Done (GUI + console + REST API)** — intended receiver signs from IN_TRANSIT or DAMAGED; API validates the requested DELIVERED versus DELIVERED_DAMAGED status against persisted state |
| UC-06 | Report Damage | **Done (GUI + console + REST API)** — current holder or in-transit intended receiver may report; IN_TRANSIT becomes DAMAGED and post-delivery DELIVERED becomes DELIVERED_DAMAGED |
| UC-07 | Node Sync / Broadcast | Deprioritised — not needed with central DB model |
| UC-08 | Register User | **Done** — three-step SENDER/COURIER/RECEIVER self-registration with key generation, encrypted local storage and manual backup |
| UC-09 | Get Asset Status | **Done (GUI + console + REST API)** — ADMIN/full-party access check, `sp_GetAssetStatus`, desktop `AssetQueryService` |
| UC-10 | View Audit Trail | **Done (GUI + console + REST API)** — ADMIN/full-party access check, `sp_GetAssetTrail`, desktop `AssetQueryService` |
| UC-11 | Run Integrity Check | **Done (GUI + console + REST API)** — ADMIN-only integrity controller/DAO, writes `IntegrityCheckLog`, exposes newest-first history, desktop `IntegrityService` |
| UC-12 | Admin: Manage Users | **Done (GUI + console + REST API)** — ADMIN-only list users, update role, update account status (`ACTIVE`/`SUSPENDED`) |

---

## GUI Account & UX Requirements

The JavaFX GUI is implemented across 16 active screens; the detailed inventory and
runtime behavior live in [areas/gui.md](areas/gui.md).

### Profile screen (all roles)

| Field | Source | Notes |
|---|---|---|
| Username, friendly name, role | Nested `user` in login/register response | Kept in desktop UI state; API authorization always re-resolves the live user from the bearer session |
| Public key | Session state | Display truncated + copy-to-clipboard button |
| Private key | **Local encrypted store/manual backup — never the server** | Login attempts password-based auto-load; Profile accepts `.key`/`.txt`, verifies the wallet match and caches it for the session |

Private key is never stored in the DB by design (ADR-002). The GUI must manage it locally.

---

### Account settings (all roles)

Neither of these is covered by an existing UC. Both need new API endpoints when implemented.

| Feature | Needs |
|---|---|
| Change password | New `PATCH /api/auth/password` endpoint |
| Change friendly name | New `PATCH /api/auth/profile` endpoint |

---

### Role dashboards — "My packages" landing screen

The landing screen after login should answer the role's obvious question immediately.

| Role | Question | DB query | API endpoint needed |
|---|---|---|---|
| SENDER | Where are my shipments? | `ShipmentAsset WHERE sender_public_key = pk` | `GET /api/sender/shipments` — complete newest-first list |
| COURIER | What am I holding or able to pick up? | current-holder rows plus global `CREATED` rows | `GET /api/courier/dashboard` |
| RECEIVER | What's coming to me? | `ShipmentAsset WHERE intended_receiver_public_key = pk` | `GET /api/receiver/dashboard` |

All three role dashboards are API-backed. The dedicated sender shipment endpoint
returns the complete list; dashboard endpoints return metrics plus bounded recent
rows for landing-screen use.

Each row in the dashboard list should be drillable to a **Shipment Detail** screen showing full status + audit trail (UC-09 + UC-10 combined).

---

### Address book / Identity aliases (critical for usability)

The `IdentityAlias` table exists specifically for this. Without it, every input field that takes a public key requires the user to paste a 182-character hex string — which is not usable in practice.

**Impact per UC:**

| UC | Without address book | With address book |
|---|---|---|
| UC-03 Initiate Shipment | Sender pastes receiver's 182-char key | Sender picks "Bob (Receiver)" from contacts |
| UC-04 Accept Custody | Courier pastes current holder's 182-char key | Courier picks from known contacts |
| UC-05/06 | Same problem | Same fix |

This is UC-11 in the design. It should be treated as infrastructure for the GUI, not an optional feature.

---

### Notifications

`NotificationService` is in the design but deprioritised. Without it, users must poll manually to discover state changes. Minimum viable behaviour when UC-05/06 land:

| Event | Who to notify |
|---|---|
| Custody accepted (UC-04) | Intended receiver — "Your package is in transit" |
| Delivery confirmed (UC-05) | Sender — "Your shipment was delivered" |
| Damage reported (UC-06) | Sender + intended receiver |

In-app notification badge is sufficient for the initial build; push/email is out of scope.

---

### DB read support summary

All raw data is already being written correctly. Gaps are in the API layer, not the schema.

| GUI feature | DB has it? | API has it? |
|---|---|---|
| Asset status by ID | Yes — `sp_GetAssetStatus` | Yes — `GET /api/shipments/{assetId}/status` |
| Full audit trail by ID | Yes — `sp_GetAssetTrail` | Yes — `GET /api/shipments/{assetId}/trail` |
| Courier held/pickup rows | Yes — `ShipmentAsset` queries | Yes — `GET /api/courier/dashboard` |
| My sent shipments (SENDER) | Yes — query on `sender_public_key` | Yes — `GET /api/sender/shipments` |
| Incoming shipments (RECEIVER) | Yes — query on `intended_receiver_public_key` | Yes — `GET /api/receiver/dashboard` |
| Pre-transfer custody context (COURIER/ADMIN) | Yes — `ShipmentAsset` + `Users` joins | Yes — `GET /api/shipments/custody/context/{assetId}` |
| Integrity-check history (ADMIN) | Yes — `IntegrityCheckLog` | Yes — `GET /api/integrity/history` |
| Address book | Yes — `IdentityAlias` table | No — UC-11 not started |
| Change password / profile | No stored proc | No |

---

## API-Backed UC Implementation Pattern

New use cases should use the REST API path unless there is a documented reason not to.

```text
Desktop controller or ConsoleApp
  -> desktop service
  -> ApiClient
  -> alice-api controller
  -> alice-api DAO
  -> Azure SQL
```

Responsibilities:

| Layer | Owns |
|---|---|
| UI / ConsoleApp | Collect input, display success/failure, never perform business persistence |
| Desktop service | Build domain transaction, load/use private key, sign payload, call `ApiClient` |
| `ApiClient` | Serialize DTO, attach the process-memory bearer token, clear it on protected `401`, and preserve status/body on other failures |
| API security/controller | Resolve `SessionPrincipal`, require signed actor = principal, validate request boundary, return meaningful 4xx/5xx responses |
| API DAO | Rebuild/verify canonical signed payloads, enforce state/party rules, and persist rows in FK-safe transactions |
| Domain classes | Define canonical payload/hash/signature formulas |

Checklist for every API-backed UC:

1. Add/update the desktop service method and keep it UI-agnostic.
2. Add/update `ApiClient` method; do not collapse failures to `false` without the status/body.
3. Add API DTO, controller route, and DAO method.
4. Compare `ApiClient` path with controller `@RequestMapping` + method mapping.
5. Compare DAO insert order with `database/alice_database_setup_azure.sql` foreign keys.
6. Compare API hash/signature/timestamp logic with `com.alice.blockchain` domain methods.
7. Add focused unit tests plus at least one real-path smoke/integration check when persistence is involved.
8. Update `docs/areas/api.md`, `docs/areas/console-app.md`, and this UC status table.
9. After deploy, verify Azure Log stream shows the expected request and status.

All routes except login and registration require `Authorization: Bearer <token>`.
Never add caller identity as a query parameter or custom header. Read/admin routes use
the principal public key directly; mutation DTO actor fields remain only because they
are signed and must match that principal.

Public keys are stored full-length in `Users.public_key VARCHAR(200)` (182-char
secp256r1 X.509 DER hex + 18-char margin). For UC-03 through UC-06, the API rebuilds
the canonical payload from request fields, compares it with the submitted payload,
and verifies the `SHA256withECDSA` signature against the acting wallet before any DB
mutation. Integrity checks therefore operate on field-bound, authenticated ledger
transactions rather than arbitrary client hashes.

Azure seed identities are suspended placeholder rows used only by the sample ledger;
they have no production credentials and cannot sign. Use freshly registered accounts
for login and signature workflows. Bootstrap the first real administrator under
database-owner control, then use Manage Users for later promotions.

## Design Deviations

These are intentional departures from the original sequence diagrams, recorded here so future sessions don't re-litigate them.

### UC-02: Authentication changed to username/password
**Original design:** User logs in by providing their private key file; system derives public key and looks up the session.
**Actual implementation:** User logs in with username + password. New passwords use
standard BCrypt (new inputs are capped at 72 UTF-8 bytes); a successful legacy
SHA-256 login upgrades the row to an adaptive BCrypt representation. Login/registration issue
an opaque 256-bit Base64URL bearer token, store only its SHA-256 hash in
`AuthenticationSession`, and expire it after 12 hours. The key pair is still generated
at registration, but the private key is used locally for transaction signing, not login.
**Reason:** Private-key-only login is unfamiliar UX and loses the session permanently if the file is lost. Username/password bridges the usability gap.

### Users table schema extended
**Original design:** `Users(public_key, friendly_name, role, created_at)`
**Actual schema:** `Users(public_key, username, password_hash, friendly_name, role, account_status, created_at)`
`username` and `password_hash` support username/password login. `account_status` supports UC-12 admin suspension/reactivation. Public key remains the primary key.

### NetworkService / P2P deprioritised
All clients share one central SQL Server, so node-to-node sync (UC-07) and block broadcasting are not needed. `NetworkService` is retained in the design for architectural completeness but will not be implemented.

---

## Implementation Conventions

| Convention | Value |
|---|---|
| Password hashing | Standard BCrypt for new values (maximum 72 UTF-8 bytes); successful legacy SHA-256 login upgrades to standard or versioned `{bcrypt-sha256}` adaptive storage; `VARCHAR(255)` |
| Key pair algorithm | EC secp256r1 via `java.security.KeyPairGenerator` (NIST P-256) |
| Public key storage | Hex-encoded X.509 DER, full-length 182 chars (`VARCHAR(200)`, 18-char margin) |
| Private key delivery | One-time registration response; per-account AES-GCM files under `~/.alice/keys/` plus manual `.key` backup; never stored in DB/API |
| API base URL | JVM `alice.api.baseUrl` > `ALICE_API_BASE_URL` > production Azure default |
| Scene navigation | `App.loadScene("screen.fxml")` — static method, CSS auto-applied |
| Session state | API: hashed opaque token in `AuthenticationSession`, 12-hour expiry, live-user principal. Desktop: raw token/user only in process memory, cleared on `401`/logout |
| DB connection | New desktop flows use `ApiClient` -> `alice-api`; `DBConnection.get()` remains for legacy DAO tests/direct fallback |
| Run method | `.\mvnw javafx:run` only — direct IntelliJ run breaks JavaFX module path |

---

## Sequence Diagrams

```
Notation:
  ├─label──────────────────────►│   call (left-to-right)
  │◄──────────────────────label─┤   call (right-to-left) / return with value
  ├─«new» ClassName.create()───►│   object creation
  ╔═[alt/loop: condition]════╗     combined fragment
  ╠═[else]══════════════════╣
  ╚══════════════════════════╝
  [ext] = external system (outside A.L.I.C.E. boundary)
```

---

### UC-01: Generate Cryptographic Wallet

```
  User           WalletCtrl       CryptoSvc        Wallet          DBSvc
   │                  │                │               │                │
   ├─createWallet()──►│                │               │                │
   │                  ├─generateKeyPair()─────────────►│               │
   │                  │                ├─«new» create(pk,sk)───────────►│
   │                  │◄─w:Wallet──────┤               │                │
   │◄─displayPublicKey(pk)─────────────┤               │                │
   │◄─promptBackupPrivateKey(sk)───────┤               │                │
   │                  │                │               │                │
   ├─confirmBackup()──►                │               │                │
   │                  ├─setBackedUp(true)──────────────►               │
   │                  ├─saveWalletConfig(w)─────────────────────────────►
   │                  │◄────────────────────────────────────saveConfirmed
   │◄─walletReady()───┤                │               │                │
   │                  │                │               │                │
   ╔═[ext: user aborts backup]══════════════════════════════════════════╗
   ║  warn: losing Private Key = permanent loss of identity and assets  ║
   ╚════════════════════════════════════════════════════════════════════╝
```

---

### UC-02: Authenticate Session

```
 User      LoginCtrl     Desktop Auth/ApiClient      API Auth/Session       Azure SQL
  │            │                   │                         │                  │
  ├─username,password─────────────►│                         │                  │
  │            │                   ├─POST /api/auth/login────►                  │
  │            │                   │                         ├─find ACTIVE user─►
  │            │                   │                         │◄─user+hash────────┤
  │            │                   │                         ├─verify BCrypt     │
  │            │                   │                         │  or legacy SHA-256│
  │            │                   │                         ├─upgrade legacy────►
  │            │                   │                         ├─store token hash──►
  │            │                   │◄─user,token,expiresAt───┤                  │
  │            │                   ├─cache token in memory   │                  │
  │◄─role dashboard───────────────┤                         │                  │
  │            │                   │                         │                  │
  │            │ protected call    ├─Authorization: Bearer──►                  │
  │            │                   │                         ├─hash+resolve/live user
  │            │                   │                         │◄─SessionPrincipal─┤
```

---

### UC-03: Initiate Shipment

```
Notes: NTPSvc calls [NTP Server] internally. NetSvc broadcasts to [Peer Nodes];
       peers validate + mine; minedBlock returned. Block.computeHash() run inside Chain.

  Sender    ShipCtrl    Asset      InitTx     Wallet    NTPSvc    NetSvc     Chain     DBSvc
    │            │          │          │          │         │         │          │         │
    ├─newShipment()─────────►          │          │         │         │          │         │
    │◄─promptMetadataInput()┤          │          │         │         │          │         │
    │            │          │          │          │         │         │          │         │
    ├─inputMetadata(details,receiverPK)►          │         │         │          │         │
    │            ├─«new» Asset.create(details)────►         │         │          │         │
    │            │          ├─generateAssetId()   │         │         │          │         │
    │            ├─getVerifiedTimestamp()──────────────────►│         │          │         │
    │            │◄─timestamp────────────────────────────── ┤         │          │         │
    │            ├─«new» InitTx.create(assetId,senderPK,receiverPK,metadata,ts)──►         │
    │◄─displayTransactionForSigning(tx)──┤        │          │         │          │         │
    │            │          │          │          │         │         │          │         │
    ├─signTransaction(privateKey)────────────────►│         │         │          │         │
    │            ├─formatPayload()───────────────────────── ►         │          │         │
    │            │◄─payload──────────────────────────────── ┤         │          │         │
    │            ├─sign(payload)──────────────────►          │         │          │         │
    │            │◄─signature─────────────────────┤          │         │          │         │
    │            ├─setSignature(sig)───────────────────────► │         │          │         │
    │            ├─broadcastTransaction(signedTx)────────────────────►│          │         │
    │            │◄─broadcastConfirmed (peers mined)─────────────────┤│          │         │
    │            ├─addBlock(minedBlock)────────────────────────────────────────── ►         │
    │            ├─syncBlock(minedBlock)──────────────────────────────────────────────────── ►
    │            │◄──────────────────────────────────────────────────────────────────syncConfirmed
    │◄─shipmentInitiated(assetId)────────┤        │          │         │          │         │
    │            │          │          │          │         │         │          │         │
    ╔═[ext: blank metadata fields]═══════════════════════════════════════════════════════════╗
    ║  System disables "Sign" button until all fields are complete.                          ║
    ╚════════════════════════════════════════════════════════════════════════════════════════╝
```

---

### UC-04: Transfer Custody

```
Notes: NTPSvc calls [NTP Server] internally. NetSvc broadcasts to [Peer Nodes]; peers mine.

  Courier   CustodyCtrl   Chain     CustodyTx   Wallet    NTPSvc    NetSvc    Notif     DBSvc
    │             │           │          │          │         │         │         │         │
    ├─enterAssetId(id)────────►          │          │         │         │         │         │
    │             ├─getAssetState(id)────►          │         │         │         │         │
    │             │◄─currentState────────┤          │         │         │         │         │
    │◄─displayAssetState(holder,status)──┤          │         │         │         │         │
    │             │           │          │          │         │         │         │         │
    ├─selectAcceptCustody()───►           │          │         │         │         │         │
    │             ├─getVerifiedTimestamp()──────────────────── ►         │         │         │
    │             │◄─timestamp──────────────────────────────── ┤         │         │         │
    │             ├─«new» CustodyTx.create(assetId,fromPK,courierPK,ts)──►         │         │
    │◄─displayTransactionForSigning(tx)──┤          │          │         │         │         │
    │             │           │          │          │         │         │         │         │
    ├─signCustodyTransfer(privateKey)─────────────────────────►          │         │         │
    │             ├─formatPayload()──────────────────────────────────── ►│         │         │
    │             │◄─payload────────────────────────────────────────────┤│         │         │
    │             ├─sign(payload)──────────────────────────── ►          │         │         │
    │             │◄─signature─────────────────────────────── ┤          │         │         │
    │             ├─setSignature(sig)───────────────────────── ►          │         │         │
    │             ├─broadcastTransaction(signedTx)───────────────────────────────── ►         │
    │             │◄─broadcastConfirmed──────────────────────────────────────────── ┤         │
    │             ├─addBlock(minedBlock)────────────────────── ►          │         │         │
    │             ├─syncBlock(minedBlock)───────────────────────────────────────────────────── ►
    │             │◄──────────────────────────────────────────────────────────────────syncConfirmed
    │             ├─alertReceiver(receiverPK,assetId)───────────────────────────────►│         │
    │             │◄─alertSent──────────────────────────────────────────────────────┤│         │
    │◄─custodyTransferred(assetId)───────┤          │          │         │         │         │
    │             │           │          │          │         │         │         │         │
    ╔═[ext: asset already "Delivered"]════════════════════════════════════════════════════════╗
    ║  P2P consensus rules reject the invalid transaction.                                    ║
    ╚═════════════════════════════════════════════════════════════════════════════════════════╝
```

---

### UC-05: Confirm Final Delivery

```
Notes: NTPSvc calls [NTP Server] internally. NetSvc broadcasts to [Peer Nodes]; peers mine.

  Receiver  DeliveryCtrl  Chain    DeliveryTx  Wallet    NTPSvc    NetSvc    Notif     DBSvc
    │             │           │          │          │         │         │         │         │
    ├─enterAssetId(id)────────►          │          │         │         │         │         │
    │             ├─getAssetState(id)────►          │         │         │         │         │
    │             │◄─currentState────────┤          │         │         │         │         │
    │◄─displayAssetState(holder,status)──┤          │         │         │         │         │
    │             │           │          │          │         │         │         │         │
    ├─selectConfirmReceipt()──►           │          │         │         │         │         │
    │             ├─getVerifiedTimestamp()──────────────────── ►         │         │         │
    │             │◄─timestamp──────────────────────────────── ┤         │         │         │
    │             ├─«new» DeliveryTx.create(assetId,receiverPK,"Delivered",ts)──────►        │
    │◄─displayTransactionForSigning(tx)──┤          │          │         │         │         │
    │             │           │          │          │         │         │         │         │
    ├─signDeliveryTransaction(privateKey)────────────────────── ►         │         │         │
    │             ├─formatPayload()──────────────────────────────────── ►│         │         │
    │             │◄─payload────────────────────────────────────────────┤│         │         │
    │             ├─sign(payload)──────────────────────────── ►          │         │         │
    │             │◄─signature─────────────────────────────── ┤          │         │         │
    │             ├─setSignature(sig)───────────────────────── ►          │         │         │
    │             ├─broadcastTransaction(signedTx)───────────────────────────────── ►         │
    │             │◄─broadcastConfirmed──────────────────────────────────────────── ┤         │
    │             ├─addBlock(minedBlock)────────────────────── ►          │         │         │
    │             ├─syncBlock(minedBlock)───────────────────────────────────────────────────── ►
    │             │◄──────────────────────────────────────────────────────────────────syncConfirmed
    │             ├─alertSenderAndCourier(senderPK,courierPK,assetId)──────────────► │         │
    │             │◄─alertSent──────────────────────────────────────────────────────┤│         │
    │◄─deliveryConfirmed(assetId)────────┤          │          │         │         │         │
    │             │           │          │          │         │         │         │         │
    ╔═[ext: non-Receiver tries to confirm receipt]═════════════════════════════════════════════╗
    ║  System rejects: signature does not match assigned Receiver's Public Key.                ║
    ╚══════════════════════════════════════════════════════════════════════════════════════════╝
```

---

### UC-06: Flag Damaged Asset

```
Notes: NTPSvc calls [NTP Server] internally. NetSvc broadcasts to [Peer Nodes]; peers mine.

  Actor     DamageCtrl    Chain    DamageRptTx  Wallet   NTPSvc    NetSvc    DBSvc
    │             │           │          │          │        │         │         │
    ├─initiateCustodyDeliveryTransaction()►         │        │         │         │
    │             ├─getAssetState(assetId)──────────►        │         │         │
    │             │◄─currentState───────────────────┤        │         │         │
    │◄─displayTransactionContext(state)──┤          │        │         │         │
    │             │           │          │          │        │         │         │
    ├─toggleDamageFlag()──────►           │          │        │         │         │
    │◄─promptDamageDescription()─────────┤          │        │         │         │
    │             │           │          │          │        │         │         │
    ├─inputDamageDescription(text)────────►          │        │         │         │
    │             ├─getVerifiedTimestamp()──────────────────── ►        │         │
    │             │◄─timestamp──────────────────────────────── ┤        │         │
    │             ├─«new» DamageRptTx.create(assetId,reporterPK,true,text,ts)────► │
    │◄─displayTransactionForSigning(tx)──┤          │         │        │         │
    │             │           │          │          │        │         │         │
    ├─signTransaction(privateKey)─────────────────── ►        │         │         │
    │             ├─formatPayload()──────────────────────────────────── ►         │
    │             │◄─payload────────────────────────────────────────────┤         │
    │             ├─sign(payload)──────────────────── ►        │         │         │
    │             │◄─signature─────────────────────── ┤        │         │         │
    │             ├─setSignature(sig)──────────────────────────►         │         │
    │             ├─broadcastTransaction(signedTx)──────────────────────►│         │
    │             │◄─broadcastConfirmed────────────────────────────────── ┤         │
    │             ├─addBlock(minedBlock)────────────────────── ►          │         │
    │             ├─syncBlock(minedBlock)──────────────────────────────────────────►
    │             │◄──────────────────────────────────────────────────────syncConfirmed
    │◄─damageFlagged(assetId)────────────┤          │         │        │         │
    │             │           │          │          │        │         │         │
    ╔═[ext: actor not authorized]══════════════════════════════════════════════════╗
    ║  P2P network nodes reject the cryptographic signature.                       ║
    ╚══════════════════════════════════════════════════════════════════════════════╝
```

---

### UC-07: Synchronize Local Node

```
Notes: NetSvc calls [Peer Nodes] for ping/height/download. Block.computeHash() called per block.

  User      SyncCtrl     NetSvc       Chain        DBSvc
   │             │            │            │            │
   ├─syncNetwork()────────────►            │            │
   │             ├─pingPeers()────────────►│            │
   │             │◄─activePeers───────────┤│            │
   │             │            │            │            │
   ╔═[alt: activePeers is empty]═════════════════════════════════╗
   ║  │◄─alertOffline("No peers found")──┤                       ║
   ╠═[else: peers available]═════════════════════════════════════╣
   ║  │             ├─requestBlockHeight()────────────►│         ║
   ║  │             │◄─peerBlockHeight───────────────── ┤        ║
   ║  │             ├─getLatestBlock()────────────────── ►        ║
   ║  │             │◄─latestBlock (localHeight)────────┤        ║
   ║  │             ├─downloadBlocks(localHeight+1)─────►│       ║
   ║  │             │◄─missingBlocks─────────────────────┤│      ║
   ║  │             │            │            │            │      ║
   ║  ╔═[loop: for each downloaded block]═════════════════╗      ║
   ║  ║  │             ├─computeHash(block)──►│            ║      ║
   ║  ║  │             │◄─computedHash────────┤│           ║      ║
   ║  ║  │             ├─addBlock(verified)───►│            ║      ║
   ║  ║  │             ├─syncBlock(block)─────────────────►║      ║
   ║  ║  │             │◄─synced──────────────────────────┤║      ║
   ║  ╚══════════════════════════════════════════════════════╝    ║
   ║  │◄─syncComplete()────────────────┤            │            ║
   ╚═════════════════════════════════════════════════════════════╝
```

---

### UC-08: Verify Ledger Integrity

```
  Admin        IntegrityCtrl    DBSvc          Chain
   │                 │              │               │
   ├─verifyIntegrity()─────────────►│              │
   │                 ├─getAllBlocks()──────────────►│
   │                 │◄─blockDataList──────────────┤│
   │                 ├─isChainValid()───────────────►
   │                 │              │               │
   │                 ╔═[loop: for each block in chain]═══════════════╗
   │                 ║              │               ├─computeHash()  ║
   │                 ║              │               │◄─computedHash  ║
   │                 ║              │  compare: computedHash == block.currentHash   ║
   │                 ║              │  compare: block.previousHash == prev.currentHash ║
   │                 ╚═══════════════════════════════════════════════╝
   │                 │◄─isValid─────────────────────┤
   │                 │              │               │
   ╔═[alt: isValid == true]══════════════════════════════════╗
   ║  │◄─displayIntegrityIntact()────┤               │       ║
   ╠═[else: hash mismatch detected]══════════════════════════╣
   ║  │◄─alertTampered(mismatchDetails)──┤            │      ║
   ╚═════════════════════════════════════════════════════════╝
```

---

### UC-09: Track Asset Status

```
  User     AssetTrackCtrl    DBSvc
   │              │              │
   ├─enterAssetId(id)────────────►
   │              ├─queryAssetState(id)──►
   │              │◄─assetState──────────┤
   │              │              │
   ╔═[alt: assetState found]══════════════════════════╗
   ║  │◄─displayAssetStatus(holderPK, status)────┤    ║
   ╠═[else: invalid Asset ID]═════════════════════════╣
   ║  │◄─displayNotFound("Asset does not exist")──┤   ║
   ╚══════════════════════════════════════════════════╝
```

---

### UC-10: View Immutable Audit Trail

```
  User      AuditCtrl         DBSvc
   │              │               │
   ├─viewFullHistory(assetId)──────►
   │              ├─queryAllTransactions(assetId)──►
   │              │◄─transactionList───────────────┤
   │              │               │
   ╔═[alt: transactionList not empty]════════════════════════╗
   ║  │◄─displayAuditTrail(transactionList)──┤               ║
   ╠═[else: no transactions found]═══════════════════════════╣
   ║  │◄─displayNotFound("No transactions found")──┤         ║
   ╚═════════════════════════════════════════════════════════╝
```

---

### UC-11: Manage Known Identities

```
  Admin      IdentityCtrl    CryptoSvc       DBSvc
   │               │               │             │
   ├─navigateToAddressBook()───────►│            │
   │◄─displayAddressBook()─────────┤│            │
   │               │               │             │
   ├─selectAddContact()────────────►             │
   │◄─displayContactForm()─────────┤             │
   │               │               │             │
   ├─enterNameAndPublicKey(name,pk)─►             │
   │               ├─verifyKeyFormat(pk)──────────►
   │               │◄─isValid─────────────────────┤
   │               │               │             │
   ╔═[alt: isValid == true]═══════════════════════════════════════╗
   ║  ├─«new» IdentityAlias.create(name, pk)                      ║
   ║  ├─saveAlias(name, pk)───────────────────────────────────────►
   ║  │◄─saveConfirmed──────────────────────────────────────────── ┤
   ║  │◄─displayAliasApplied(name)──────┤                          ║
   ╠═[else: invalid Public Key format]════════════════════════════╣
   ║  │◄─displayInvalidKeyError("Invalid Public Key format.")──┤   ║
   ╚══════════════════════════════════════════════════════════════╝
```

---

### UC-12: Manage Node Configuration

```
  Admin     NodeConfigCtrl    NodeConfig     NetSvc
   │               │               │             │
   ├─openNetworkSettings()─────────►             │
   │               ├─getListeningPort()──────────►
   │               │◄─port──────────────────────┤│
   │◄─displayNetworkSettings(port,peerList)──────┤│            │
   │               │               │             │
   ├─addPeerIpAddress(ip)──────────►             │
   │               ├─addPeer(ip)───►             │
   │               ├─attemptHandshake(ip)─────────►
   │               │◄─handshakeSuccess────────────┤
   │               │               │             │
   ╔═[alt: handshakeSuccess == true]═══════════════════════╗
   ║  │◄─displayPeerConnected(ip)──────┤           │        ║
   ╠═[else: peer unresponsive]═════════════════════════════╣
   ║  │◄─displayPeerInactive(ip,"Saved for future retries")┤║
   ╚═══════════════════════════════════════════════════════╝
```

---

## Class Diagram

### Layer Structure

```
 ╔══════════════════════════════════════════════════════════════════════════════╗
 ║  CONTROLLER LAYER  (alice.controller)                                        ║
 ║  WalletCtrl · SessionCtrl · ShipmentCtrl · CustodyCtrl · DeliveryCtrl       ║
 ║  DamageCtrl · SyncCtrl · IntegrityCtrl · AssetTrackingCtrl · AuditCtrl      ║
 ║  IdentityCtrl · NodeConfigCtrl                                               ║
 ╠══════════════════════════════════════════════════════════════════════════════╣
 ║  SERVICE LAYER  (alice.service)  «Pure Fabrication»                          ║
 ║  CryptoService · NetworkService · NTPClient                                  ║
 ║  NotificationService · DatabaseSyncService                                   ║
 ╠══════════════════════════════════════════════════════════════════════════════╣
 ║  DOMAIN LAYER  (alice.domain)                                                ║
 ║  Blockchain ◆──[1..*]── Block ◇──[1]── Transaction (abstract)               ║
 ║  Transaction subtypes: InitiateTransaction · CustodyTransferTransaction      ║
 ║                        DeliveryTransaction · DamageReportTransaction         ║
 ║  Wallet · AuthenticationSession · ShipmentAsset                              ║
 ║  IdentityAlias · NodeConfiguration                                           ║
 ╚══════════════════════════════════════════════════════════════════════════════╝
       │ Controllers use (──►) Services and Domain objects
       │ Controllers create (··►) Domain objects (GRASP: Creator)
       │ No cross-layer dependencies other than Controller → Service/Domain
```

---

### Transaction Inheritance Hierarchy

```
          ┌─────────────────────────────────┐
          │ «abstract» Transaction          │
          ├─────────────────────────────────┤
          │ - transactionId: String         │
          │ - assetId: String               │
          │ - timestamp: long               │
          │ - signature: String             │
          │ - type: String                  │
          ├─────────────────────────────────┤
          │ + «abstract» formatPayload()    │
          │ + getSignableData(): String     │
          │ + setSignature(sig): void       │
          └──────────────┬──────────────────┘
                         │ extends (▲)
          ┌──────────────┼────────────────┬──────────────────────┐
          ▼              ▼                ▼                      ▼
  ┌───────────────┐  ┌───────────────┐  ┌───────────────┐  ┌───────────────────┐
  │InitiateTx     │  │CustodyTransfer│  │DeliveryTx     │  │DamageReportTx     │
  ├───────────────┤  │Tx             │  ├───────────────┤  ├───────────────────┤
  │-senderPK      │  ├───────────────┤  │-receiverPK    │  │-reporterPK        │
  │-receiverPK    │  │-fromPK        │  │-deliveryStatus│  │-isDamaged: boolean│
  │-metadata      │  │-toPK          │  ├───────────────┤  │-damageDescription │
  ├───────────────┤  ├───────────────┤  │+formatPayload │  ├───────────────────┤
  │+formatPayload │  │+formatPayload │  └───────────────┘  │+formatPayload()   │
  └───────────────┘  └───────────────┘                     └───────────────────┘
```

---

### Blockchain Composition Chain

```
  ┌──────────────────────────┐              ┌─────────────────────────┐
  │ Blockchain               │◆──── [1..*]──│ Block                   │
  ├──────────────────────────┤              ├─────────────────────────┤
  │ - chain: List<Block>     │              │ - previousHash: String  │
  ├──────────────────────────┤              │ - currentHash: String   │
  │ + addBlock(block)        │              │ - timestamp: long       │
  │ + createBlock(tx): Block │              ├─────────────────────────┤
  │ + getAssetState(id): Tx  │              │ + computeHash(): String │
  │ + getLatestBlock(): Block│              │ + addTransaction(tx)    │
  │ + isChainValid(): boolean│              └────────────┬────────────┘
  └──────────────────────────┘                           │◇──── [1]
                                                         ▼
                                              Transaction (abstract)
                                              (see hierarchy above)
```

---

### Wallet & Identity Classes

```
  ┌───────────────────────────────┐      ┌──────────────────────────────┐
  │ Wallet                        │      │ AuthenticationSession        │
  ├───────────────────────────────┤      ├──────────────────────────────┤
  │ - privateKey: String          │      │ - sessionId: UUID            │
  │ - publicKey: String           │      │ - publicKey: String          │
  │ - isBackedUp: boolean         │      │ - tokenHash: String          │
  ├───────────────────────────────┤      └──────────────────────────────┘
  │ + setBackedUp(boolean)        │
  │ + getPublicKey(): String      │      ┌──────────────────────────────┐
  │ + sign(data): String          │      │ IdentityAlias                │
  └───────────────────────────────┘      ├──────────────────────────────┤
                                         │ - friendlyName: String       │
  ┌───────────────────────────────┐      │ - mappedPublicKey: String    │
  │ ShipmentAsset                 │      └──────────────────────────────┘
  ├───────────────────────────────┤
  │ - assetId: String             │      ┌──────────────────────────────┐
  │ - metadata: String            │      │ NodeConfiguration            │
  │ - status: String              │      ├──────────────────────────────┤
  │ - genesisTimestamp: long      │      │ - listeningPort: int         │
  ├───────────────────────────────┤      │ - peerIpList: List<String>   │
  │ + generateAssetId(): String   │      ├──────────────────────────────┤
  └───────────────────────────────┘      │ + addPeer(ip): void          │
                                         │ + getListeningPort(): int    │
                                         └──────────────────────────────┘
```

---

### Users & Roles (Central DB)

```
  ┌───────────────────────────────┐
  │ users                         │  (SQL table, not a domain class)
  ├───────────────────────────────┤
  │ - public_key: NVARCHAR (PK)   │
  │ - friendly_name: NVARCHAR     │
  │ - role: NVARCHAR              │  -- ADMIN | SENDER | COURIER | RECEIVER
  └───────────────────────────────┘
```

The class sketch above is conceptual; current API sessions are persisted in the
`AuthenticationSession` table and exposed to controllers as `SessionPrincipal`.
Spring Security resolves each bearer token against an unexpired active session joined
to the live `Users` row. Desktop controllers use cached user metadata for display,
but API authorization never trusts that client copy.

---

### Controller → Service/Domain Dependency Map

| Controller | Uses Services | Uses Domain |
|---|---|---|
| WalletController | CryptoService, DatabaseSyncService | Wallet |
| SessionController | CryptoService, DatabaseSyncService | Wallet, AuthenticationSession |
| ShipmentController | NTPClient, NetworkService, DatabaseSyncService | Blockchain, ShipmentAsset, InitiateTransaction, Wallet |
| CustodyController | NTPClient, NetworkService, NotificationService, DatabaseSyncService | Blockchain, CustodyTransferTransaction, Wallet |
| DeliveryController | NTPClient, NetworkService, NotificationService, DatabaseSyncService | Blockchain, DeliveryTransaction, Wallet |
| DamageController | NTPClient, NetworkService, DatabaseSyncService | Blockchain, DamageReportTransaction, Wallet |
| SyncController | NetworkService, DatabaseSyncService | Blockchain |
| IntegrityController | DatabaseSyncService | Blockchain |
| AssetTrackingController | DatabaseSyncService | — |
| AuditController | DatabaseSyncService | — |
| IdentityController | CryptoService, DatabaseSyncService | IdentityAlias |
| NodeConfigController | NetworkService | NodeConfiguration |

---

## GRASP Pattern Map

| Pattern | Where Applied |
|---|---|
| **Controller** | All 12 UC-specific controllers; each owns the system operations from its UC |
| **Creator** | `Blockchain` creates `Block`; `Block` aggregates `Transaction`; controllers create their own Transaction subtypes and domain objects (per PUML `create` calls) |
| **Information Expert** | Each object operates on its own data (e.g., `Wallet.sign()`, `Block.computeHash()`, `Transaction.formatPayload()`) |
| **Polymorphism** | Abstract `Transaction` with 4 concrete subtypes; `formatPayload()` varies per subtype |
| **Pure Fabrication** | All 5 service classes have no domain counterpart — invented to achieve Low Coupling |
| **Indirection** | Services stand between controllers and external infrastructure (NTP Server, Peer Nodes, local DB) |
| **Low Coupling** | Controllers depend on services/domain; no controller-to-controller dependencies |
| **Protected Variations** | Abstract `Transaction` hides variation in payload format from all callers |
