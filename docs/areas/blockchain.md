# Blockchain Domain

The largest and most security-critical domain in the project. This file explains how the pieces fit together. The class-level details are in [project-design.md](../project-design.md#class-diagram).

Package: `com.alice.blockchain`

---

## What it is

A.L.I.C.E.'s ledger is a chain of `Block`s. Each block contains one or more `Transaction`s. Each transaction is signed with the actor's EC private key. Every block stores the SHA-256 hash of its predecessor, so any tampering with old data invalidates the chain from that point forward.

Currently single-node only — no P2P sync (see [ADR](../decisions/) and the deployment model in `project-design.md`).

---

## Core classes

### `CryptoUtil`
Pure static utility. Wraps the JDK `java.security.*` APIs.

| Method | What it does |
|---|---|
| `sha256(String) → String` | UTF-8 → SHA-256 → 64-char lowercase hex |
| `generateKeyPair() → KeyPair` | EC `secp256r1` key pair via `SecureRandom` |
| `publicKeyToHex(PublicKey)` / `privateKeyToHex(PrivateKey)` | Hex-encode the DER-encoded form |
| `hexToPublicKey(String)` / `hexToPrivateKey(String)` | Decode the hex back into a `PublicKey` / `PrivateKey` |
| `sign(String data, PrivateKey)` | `SHA256withECDSA` signature, hex-encoded |
| `verify(data, signatureHex, publicKeyHex)` | Returns `true`/`false`. Never throws — bad inputs return `false`. |

> **Note on the curve:** `secp256r1` (also called P-256). The original design referenced `secp256k1` (Bitcoin's curve) but JDK SunEC supports r1 by default — see session log entry `2026-05-04 23:55`.

### `Wallet`
Holds the keys for a single user. Two construction modes:

```java
new Wallet(publicKeyHex, privateKey)  // at registration — both keys present
new Wallet(publicKeyHex)              // at login — public from DB; private loaded later via loadPrivateKey()
```

`sign(data)` throws `IllegalStateException` if the private key isn't loaded.

### `Transaction` (abstract) + 4 subtypes

Every transaction has:

- A UUID `transactionId`
- An `assetId` it operates on
- A `type` string matching `LedgerTransaction.tx_type` in DB
- A timestamp
- A `signature` (set after signing)
- An abstract `formatPayload()` that produces the canonical signable string
- A `computeHash()` that returns SHA-256 of `formatPayload() + signature`

```
                 Transaction (abstract)
                  │
   ┌──────────────┼──────────────┬──────────────────┐
   ▼              ▼              ▼                  ▼
InitiateTx    CustodyTransferTx  DeliveryTx    DamageReportTx
(GENESIS)     (CUSTODY_TRANSFER) (DELIVERY)    (DAMAGE_FLAG)
```

| Subtype | Created by | Fields beyond base |
|---|---|---|
| `InitiateTransaction` | UC-03 sender | `senderPK`, `receiverPK`, `metadataJson` |
| `CustodyTransferTransaction` | UC-04 courier | `fromPK`, `toPK` |
| `DeliveryTransaction` | UC-05 receiver | `receiverPK`, `deliveryStatus` |
| `DamageReportTransaction` | UC-06 anyone in custody | `reporterPK`, `isDamaged`, `damageDescription` |

The `formatPayload()` of `InitiateTransaction` and `DamageReportTransaction` SHA-256-hash the variable-length fields (`metadataJson`, `damageDescription`) before including them, so signed payloads have a bounded size.

### `Block`
Holds a list of transactions and the link to the previous block.

| Field | Notes |
|---|---|
| `height` | 0 for genesis, increments per block |
| `previousHash` | SHA-256 of the previous block's currentHash. Genesis has `'0' × 64`. |
| `timestamp` | Wall-clock at block creation |
| `transactions` | `List<Transaction>` — added via `addTransaction()` |
| `currentHash` | Set by `finalise()` once all txs are added — locks in the hash |

Hash formula:
```
currentHash = SHA-256( height + previousHash + computeMerkleRoot() + timestamp )
merkleRoot  = SHA-256( concat of every tx's computeHash() )
```

Single-tx blocks collapse the merkle root to that tx's hash.

`Block.genesis()` is the static factory for the chain's first block.

### `Blockchain`
The list of blocks, plus query helpers.

```java
Blockchain chain = new Blockchain();           // fresh chain with genesis
Blockchain chain = new Blockchain(true);       // empty — caller will load from DB

chain.createBlock(tx)                           // mints + appends a block containing `tx`
chain.addBlock(preBuiltBlock)                   // appends a block (used for DB loading)
chain.isChainValid()                            // UC-11 — verifies hashes + linkage end-to-end
chain.getLatestTransactionForAsset(assetId)     // UC-09 — newest tx affecting an asset
chain.getAllTransactionsForAsset(assetId)       // UC-10 — full audit trail
```

`isChainValid()` walks every non-genesis block and checks two things:
1. The stored `currentHash` equals the recomputed hash (content integrity).
2. Each block's `previousHash` matches the predecessor's `currentHash` (linkage integrity).

Both checks are required — testing only one is insufficient (see testing conventions).

---

## Lifecycle of a signed transaction

Walk-through using UC-03 (initiate shipment), current API-backed implementation:

```
1. ShipmentService creates ShipmentAsset(senderPK, receiverPK, metadata)
2. ShipmentService creates InitiateTransaction(asset.id, senderPK, receiverPK, metadata, ts)
3. ShipmentService asks the sender's Wallet to sign tx.formatPayload() → signature
4. tx.setSignature(signature)
5. ShipmentService sends the signed tx fields to alice-api via ApiClient
6. alice-api computes txHash, merkleRoot, and blockHash using the same formulas as the domain classes
7. alice-api inserts ShipmentAsset, Block, and LedgerTransaction in one DB transaction
```

Older direct-DAO code may still create a local `Blockchain` and call `BlockDAO`, but migrated UCs should follow the API-backed path above. Flip steps 3 and 4 and the chain hash diverges from the signed payload, breaking verifiability.

---

## DB mirror

The chain lives in memory (`Blockchain` object). The DB is an append-only mirror:

- `Block` row per `Block`
- `LedgerTransaction` row per `Transaction`
- Subtype table row per typed transaction (`CustodyRecord` / `DeliveryReceipt` / `DamageAssessment`)

In the desktop legacy DAO path, `BlockDAO.insertBlock()` cascades to `TransactionDAO.insertTransaction()` for each tx in the block. Subtype writes are dispatched by `instanceof` checks in `TransactionDAO.insertSubtype()`.

In the API-backed path, `alice-api` DAOs write the same DB mirror directly. They must preserve the same invariants:

- `tx_hash = sha256(tx.formatPayload() + signature)`
- `merkle_root = sha256(concat(tx_hash...))`
- `block_hash = sha256(height + previousHash + merkleRoot + blockTimestamp)`
- the stored `block_timestamp` must be the same value used in `block_hash`
- parent rows must be inserted before child rows (`ShipmentAsset` and `Block` before `LedgerTransaction`)

To rebuild the in-memory chain from the DB:
```
Blockchain chain = new Blockchain(true);
for each Block row (ordered by height):
    List<Transaction> txs = transactionDAO.getByBlockHeight(height);
    Block b = new Block(height, previousHash, timestamp);
    txs.forEach(b::addTransaction);
    b.finalise();
    chain.addBlock(b);
```

This is not yet wrapped in a single helper — UC-11 / UC-09 / UC-10 implementations will need it. Consider adding `Blockchain.loadFromDB(BlockDAO)` when you build the first reader-side service.

---

## Security properties

The crypto layer must guarantee:

- Same input → same hash (determinism)
- Tampered input → different hash (collision-resistant within probability)
- Sign with key A, verify with the matching public key A → true
- Sign with key A, verify with key B → false
- Tampered data → `verify()` returns false (not throws)
- Unsigned tx → `Wallet.sign()` throws `IllegalStateException`

These are enforced by `CryptoUtilTest`, `WalletTest`, and the per-subtype transaction tests. Don't relax them.

---

## Common pitfalls

| Pitfall | Why it bites |
|---|---|
| Calling `block.computeHash()` before `finalise()` | `currentHash` is null — `isChainValid()` returns false silently |
| Mutating a transaction after `block.finalise()` | The block's hash captured the old state; the transaction's hash changes; chain is invalid |
| Calling `tx.computeHash()` before signing | Hash includes `signature == null`, so it differs from the persisted tx_hash |
| Putting JSON metadata directly into `formatPayload()` | Large metadata bloats every signature; hash it first like `InitiateTransaction.formatPayload()` does |
| Forgetting to add the new tx type to `chk_tx_type` | DB rejects insert with check constraint failure |
| Recomputing hash formulas differently in alice-api | The DB write may return 200 OK but future integrity checks fail |
| Using a different block timestamp for hashing and persistence | Stored `block_hash` cannot be recomputed from DB rows |
| Verifying with truncated DB public keys | `CryptoUtil.verify()` needs the full DER public key hex, not the current 130-char truncated value |

---

## Testing

10 test classes, ~170 tests covering this domain:

- `CryptoUtilTest` — SHA-256 vectors, sign/verify round trip, tamper detection
- `WalletTest` — construction modes, sign-without-key error
- `TransactionTest` — shared abstract behaviour
- One test class per subtype: `InitiateTransactionTest`, `CustodyTransferTransactionTest`, `DeliveryTransactionTest`, `DamageReportTransactionTest`
- `BlockTest` — hashing, Merkle root, finalisation
- `BlockchainTest` — `isChainValid()`, query helpers

Plus DB-side integration tests in `BlockDAOTest`, `ShipmentAssetDAOTest`, `TransactionDAO` (covered indirectly).

If you change a `formatPayload()` formula or the hashing, **every persisted block becomes unverifiable**. Treat these methods as a stable contract.
