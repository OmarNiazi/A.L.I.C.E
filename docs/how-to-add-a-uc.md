# How to Add a Use Case

Recipe for implementing UC-04 through UC-12. UC-01, UC-02, UC-03, and UC-08 are already implemented or partially implemented; UC-07 is deprioritised because the central API/database deployment does not need peer sync for the base build.

Most mutating use cases now follow this path:

```text
User action
  -> Desktop service builds a domain transaction
  -> Wallet/private key signs the transaction payload
  -> ApiClient posts the signed request
  -> alice-api controller accepts it
  -> alice-api DAO persists it to Azure SQL
```

Read-only use cases still go through the API, but skip transaction signing.

---

## Before You Start

Read these in order:

1. The UC sequence diagram in [project-design.md](project-design.md).
2. The [API-backed UC implementation pattern](project-design.md#api-backed-uc-implementation-pattern).
3. The relevant area docs: [api](areas/api.md), [blockchain](areas/blockchain.md), [database](areas/database.md), and [console-app](areas/console-app.md).
4. [conventions.md](conventions.md) for package layout and error handling.
5. [src/alice/src/test/java/CLAUDE.md](../src/alice/src/test/java/CLAUDE.md) for test rules.
6. [troubleshooting.md](troubleshooting.md) if any part of Desktop/ConsoleApp -> API -> Azure SQL is already failing.

---

## Step 1 - Domain Object

Reuse existing domain types whenever possible.

Existing mutating transaction subtypes:

| UC | Transaction |
|---|---|
| UC-03 Initiate Shipment | `InitiateTransaction` |
| UC-04 Accept Custody | `CustodyTransferTransaction` |
| UC-05 Confirm Delivery | `DeliveryTransaction` |
| UC-06 Report Damage | `DamageReportTransaction` |

If a future UC needs a new transaction subtype:

1. Add it under `com.alice.blockchain`.
2. Extend `Transaction`.
3. Define a deterministic `formatPayload()`.
4. Add tests for determinism, tamper detection, and signature verification.
5. Add the `tx_type` value to the DB check constraint in `database/alice_database_setup_azure.sql`.

Do not change existing `formatPayload()` formulas casually. Persisted signatures and hashes depend on them.

---

## Step 2 - Desktop Service

Desktop services live in `src/alice/src/main/java/com/alice/service`.

For API-backed UCs, the desktop service should:

- Accept already-validated UI/console inputs.
- Build the relevant domain transaction.
- Decode/use the private key on the client side.
- Sign `tx.formatPayload()`.
- Set the signature before any hash is computed or persisted.
- Call `ApiClient`.

It should not:

- Import JavaFX.
- Write directly to SQL for migrated flows.
- Swallow API failures.
- Return only `false` when the API provides a useful error body.

Skeleton:

```java
public class CustodyService {
    private final ApiClient apiClient;

    public CustodyService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public String acceptCustody(String assetId, String fromPK, String courierPK, String privateKeyHex)
            throws Exception {
        CustodyTransferTransaction tx = new CustodyTransferTransaction(
            assetId, fromPK, courierPK, System.currentTimeMillis()
        );

        PrivateKey privateKey = CryptoUtil.hexToPrivateKey(privateKeyHex);
        tx.setSignature(CryptoUtil.sign(tx.formatPayload(), privateKey));

        return apiClient.acceptCustody(tx);
    }
}
```

---

## Step 3 - ApiClient and API Boundary

Add a method to desktop `com.alice.api.ApiClient`.

Rules:

- The path must exactly match the API controller mapping.
- Serialize a request DTO that matches the API request record/class.
- For non-2xx responses, throw an `IOException` containing status code and response body.

Example failure handling:

```java
if (res.statusCode() == 200) {
    return result;
}
throw new IOException("Accept custody failed (" + res.statusCode() + "): " + res.body());
```

Add matching API classes under `alice-api/src/main/java/com/alice/api`:

- `dto/*Request.java`
- `controller/*Controller.java`
- `db/*DAO.java`

Controllers should return useful response bodies for failures. If a DAO throws `SQLException`, keep enough detail for ConsoleApp and Azure Log stream diagnosis.

---

## Step 4 - API Persistence

API DAOs own database writes for migrated UCs.

Before writing SQL:

1. Read `database/alice_database_setup_azure.sql`.
2. Identify parent/child FK order.
3. Identify check constraints such as `chk_tx_type`.
4. Identify fields that must match blockchain domain formulas.

For multi-table writes:

- Use one JDBC transaction.
- Insert parent rows before child rows.
- Roll back on failure.
- Use parameterized SQL only.
- Use `try-with-resources`.

For blockchain writes, compare the API calculation with the domain contract:

```text
payload    = tx.formatPayload()
txHash     = sha256(payload + signature)
merkleRoot = sha256(concat(txHash...))
blockHash  = sha256(height + previousHash + merkleRoot + blockTimestamp)
```

Use the same timestamp in the hash that you persist in `Block.block_timestamp`.

---

## Step 5 - ConsoleApp Wiring

ConsoleApp is a temporary but useful real-path runner.

Add the menu option for the role allowed to perform the UC. The handler should only:

1. Prompt for input.
2. Call a service.
3. Print success/failure.

No SQL, blockchain persistence, or HTTP request construction should live in `ConsoleApp`.

Pattern:

```java
case "1" -> doAcceptCustody(user);

private static void doAcceptCustody(User user) {
    System.out.print("Asset ID: ");
    String assetId = sc.nextLine().trim();

    System.out.print("Current holder public key: ");
    String fromPK = sc.nextLine().trim();

    System.out.print("Private key hex: ");
    String privateKeyHex = sc.nextLine().trim();

    try {
        String result = custodyService.acceptCustody(
            assetId, fromPK, user.getPublicKey(), privateKeyHex
        );
        System.out.println("Done: " + result);
    } catch (Exception e) {
        System.out.println("Failed: " + e.getMessage());
    }
}
```

---

## Step 6 - Tests and Smoke Verification

Unit tests:

- Domain tests for new or changed transaction behavior.
- Desktop service tests with a capturing/fake `ApiClient`.
- Controller tests with a fake DAO.

Do not stop there for persistence UCs. Mocked tests do not prove the deployed workflow.

For DB-backed API changes, add at least one of:

- API DAO integration test against the real schema.
- Manual smoke test through ConsoleApp while Azure Log stream is open.

Deployment verification:

1. Push to `main`.
2. Wait for GitHub Actions deploy to finish.
3. Open Azure Portal -> `alice-api` -> Log stream.
4. Run the ConsoleApp flow.
5. Confirm the expected `POST` path and HTTP status.

Interpretation:

| Signal | Meaning |
|---|---|
| No request in Log stream | Desktop did not reach API |
| `404 NOT_FOUND` | Route missing or stale deployment |
| `500 INTERNAL_SERVER_ERROR` | Controller/DAO/DB failed |
| `200 OK` but bad later reads | Persistence shape may violate domain contract |

---

## Step 7 - JavaFX Controller

When the GUI is ready, the JavaFX controller should call the same desktop service used by ConsoleApp.

Rules:

- Controller handles UI state and messages.
- Service handles business orchestration.
- API handles persistence.
- Do not duplicate service logic in JavaFX.

---

## Read-Only UCs

UC-09, UC-10, and UC-11 query state instead of signing a new transaction.

Recommended shape:

```text
ConsoleApp / JavaFX controller
  -> desktop service
  -> ApiClient GET/POST
  -> API controller
  -> API DAO
  -> Azure SQL
```

UC-11 integrity check is special: it must rebuild enough blockchain state from DB rows to call `Blockchain.isChainValid()` or an equivalent verifier, then write an `IntegrityCheckLog` row.

---

## When Done

1. Run focused tests.
2. Run any available real-path smoke/integration check.
3. Update [project-design.md](project-design.md#implementation-status).
4. Update [docs/areas/api.md](areas/api.md).
5. Update [docs/areas/console-app.md](areas/console-app.md) if ConsoleApp changed.
6. Update [memory/project-state.md](../memory/project-state.md) and [memory/session-log.md](../memory/session-log.md) during handoff.
7. Add an ADR only for non-obvious architectural choices.

---

## Common Pitfalls

| Pitfall | Symptom | Fix |
|---|---|---|
| Endpoint works locally but Azure returns 404 | Stale App Service JAR or route mismatch | Push, wait for deploy, compare `ApiClient` path with controller mapping |
| Ledger row inserted before parent rows | FK constraint failure | Insert parent rows before child rows |
| `tx.setSignature()` after hashing/persistence | Hash differs from signed payload | Sign first, then compute/persist hashes |
| API recomputes block hash differently than domain | Future integrity check fails | Compare API logic with `Block` and `Transaction` domain methods |
| Client returns only `false` on API failure | Console hides SQL/controller error | Throw with HTTP status and response body |
| Service imports JavaFX | Service cannot be reused by ConsoleApp | Move UI logic to controller/ConsoleApp |
| New tx type omitted from DB constraint | SQL check constraint failure | Update `chk_tx_type` and migrate Azure schema |
| Mocked tests pass but deployed flow fails | Test skipped HTTP/API/SQL boundary | Add real-path smoke/integration coverage |
| Public key verification fails later | DB has truncated public key | Decide on full-key storage or fingerprint strategy before strict verification |
