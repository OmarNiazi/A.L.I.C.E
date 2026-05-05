# How to Add a Use Case

Recipe for implementing UC-03 through UC-12 (UC-01, UC-02, UC-08 are done; UC-07 is deprioritised). Most use cases share the same shape:

> User triggers an operation → service builds a transaction → wallet signs it → blockchain records it → DAO persists it → DB is updated.

Pick UC-03 (Initiate Shipment) as the worked example below. The other UCs that mutate the chain (UC-04, UC-05, UC-06) follow exactly the same pattern with a different `Transaction` subtype. Read-only UCs (UC-09, UC-10, UC-11) skip the signing step.

---

## Before you start

Read these in order:
1. The **sequence diagram** for the UC in [project-design.md](project-design.md) — this is the contract.
2. The **classes involved** per the controller→service/domain map in `project-design.md`.
3. The **conventions** in [conventions.md](conventions.md) — where new code goes, error handling.
4. The **testing conventions** in [src/alice/src/test/java/CLAUDE.md](../src/alice/src/test/java/CLAUDE.md).

---

## The 6-step recipe (UC-03 walkthrough)

### Step 1 — Domain object (skip if reusing existing)

For UC-03, the existing `ShipmentAsset` and `InitiateTransaction` are sufficient. Nothing to add.

If your UC needs a new transaction subtype, add it to `com.alice.blockchain`:

```java
public class MyNewTransaction extends Transaction {
    private final String someField;

    public MyNewTransaction(String assetId, String someField, long timestamp) {
        super(assetId, "MY_TYPE", timestamp);
        this.someField = someField;
    }

    @Override
    public String formatPayload() {
        return "MY_TYPE|" + assetId + "|" + someField + "|" + timestamp;
    }

    public String getSomeField() { return someField; }
}
```

Also add the type string to `LedgerTransaction.tx_type` check constraint (`chk_tx_type`) in [`alice_database_setup_azure.sql`](../database/alice_database_setup_azure.sql) — and run a schema migration if the DB already exists.

### Step 2 — Service class

One service per UC family. For UC-03, create `com.alice.service.ShipmentService`:

```java
package com.alice.service;

import com.alice.blockchain.*;
import com.alice.db.*;
import com.alice.model.ShipmentAsset;

import java.security.PrivateKey;
import java.sql.SQLException;

public class ShipmentService {

    private final ShipmentAssetDAO assetDAO = new ShipmentAssetDAO();
    private final BlockDAO blockDAO = new BlockDAO();
    private final Blockchain chain;

    public ShipmentService(Blockchain chain) {
        this.chain = chain;
    }

    public ShipmentAsset initiateShipment(String senderPK, String receiverPK,
                                          String metadataJson, PrivateKey senderPrivateKey)
            throws SQLException {
        // 1. Create the asset
        ShipmentAsset asset = new ShipmentAsset(senderPK, receiverPK, metadataJson);

        // 2. Build the genesis transaction
        InitiateTransaction tx = new InitiateTransaction(
            asset.getAssetId(), senderPK, receiverPK, metadataJson, asset.getGenesisTimestamp()
        );

        // 3. Sign it
        String signature = CryptoUtil.sign(tx.formatPayload(), senderPrivateKey);
        tx.setSignature(signature);

        // 4. Add to blockchain
        Block block = chain.createBlock(tx);

        // 5. Persist (asset first because of FK)
        assetDAO.insert(asset);
        blockDAO.insertBlock(block);

        return asset;
    }
}
```

### Step 3 — Persistence (skip if existing DAOs cover it)

For UC-03, `ShipmentAssetDAO.insert()` and `BlockDAO.insertBlock()` (which delegates to `TransactionDAO`) already exist.

If you need a new DAO method, add it to the relevant DAO. Don't create a new class unless you're mapping a new table.

### Step 4 — Wire into the console runner

Add a menu option in [`ConsoleApp.senderMenu()`](../src/alice/src/main/java/com/alice/ui/ConsoleApp.java):

```java
case "1" -> doInitiateShipment(user);
```

And implement `doInitiateShipment`:

```java
private static void doInitiateShipment(User user) {
    System.out.print("Receiver public key: ");
    String receiverPK = sc.nextLine().trim();

    System.out.print("Metadata (JSON): ");
    String metadata = sc.nextLine();

    System.out.print("Path to your private key file: ");
    String keyFile = sc.nextLine().trim();
    PrivateKey priv = CryptoUtil.hexToPrivateKey(Files.readString(Path.of(keyFile)).strip());

    try {
        ShipmentAsset asset = shipmentService.initiateShipment(
            user.getPublicKey(), receiverPK, metadata, priv
        );
        System.out.println("Shipment created. Asset ID: " + asset.getAssetId());
    } catch (Exception e) {
        System.out.println("Failed: " + e.getMessage());
    }
}
```

(Wire `shipmentService` as a static field in `ConsoleApp`.)

### Step 5 — Tests

In `src/test/java/com/alice/service/ShipmentServiceTest.java`:

- **Happy path** — `initiateShipment_validInput_persistsAssetAndBlock`
- **Failure path** — at least one (e.g. `initiateShipment_unknownReceiver_throwsX`, depending on validation)
- **Determinism** — `formatPayload()` of the resulting tx should be deterministic; sign-then-verify should round-trip

Extend `DatabaseIntegrationTest` and tag `@Tag("integration")`. Pattern:

```java
@Tag("integration")
public class ShipmentServiceTest extends DatabaseIntegrationTest {
    private final ShipmentService svc = new ShipmentService(new Blockchain());

    @Test
    void initiateShipment_validInput_persistsAssetAndBlock() throws Exception {
        KeyPair kp = CryptoUtil.generateKeyPair();
        String senderPK = CryptoUtil.publicKeyToHex(kp.getPublic());
        // ... arrange Users rows for sender + receiver ...
        ShipmentAsset asset = svc.initiateShipment(senderPK, receiverPK, "{}", kp.getPrivate());
        assertNotNull(new ShipmentAssetDAO().getById(asset.getAssetId()));
    }
}
```

Run it: `.\mvnw test "-Dtest=ShipmentServiceTest" "-Dgroups=integration"`.

### Step 6 — JavaFX controller (when GUI ready)

This step lands when Umer integrates the GUI. The controller calls the same `ShipmentService.initiateShipment()` from a button handler — no service-layer changes required.

Mark the menu option in `senderMenu()` as `[GUI: see ShipmentController]` once the GUI version exists, and remove the console-only path if the GUI fully supersedes it.

---

## Read-only UCs (UC-09, UC-10, UC-11)

These don't sign or persist — they query. Recipe collapses to:

1. **Service** — `AssetTrackingService.getAssetStatus(assetId)` returns `ShipmentAsset` from `ShipmentAssetDAO.getById()` (or runs `sp_GetAssetStatus`).
2. **Console wiring** — print result.
3. **Tests** — fewer; mostly happy path + "not found".

UC-11 (integrity check) is special: call `Blockchain.isChainValid()` after rebuilding the chain from `BlockDAO`/`TransactionDAO`. Log the result to `IntegrityCheckLog`.

---

## When you're done

1. **All tests green:** `.\mvnw test "-Dgroups=integration"`
2. **Update the UC status table** in [project-design.md](project-design.md#implementation-status)
3. **Run `/handoff`** (or update [memory/project-state.md](../memory/project-state.md) manually) so the next session knows what shifted.
4. **No new ADR needed** unless you made a non-obvious design choice (e.g. denormalising a column, adding a new dependency).

---

## Common pitfalls

| Pitfall | Symptom | Fix |
|---|---|---|
| Asset inserted after Block | FK constraint failure | Insert `ShipmentAsset` first, then `Block` (which inserts transactions referencing the asset) |
| `tx.setSignature()` after `tx.computeHash()` | Hash differs from what gets persisted | Sign first, then compute hash, then persist |
| Service holds JavaFX state | Imports `javafx.*` in service layer | Refactor — service must not know about UI |
| New tx type works but UC-11 fails | Forgot to update `chk_tx_type` constraint | Schema migration: `ALTER TABLE` to drop and re-add the check constraint |
| Test "leaks" data | Forgot to extend `DatabaseIntegrationTest` | Always extend it for DB integration tests |
