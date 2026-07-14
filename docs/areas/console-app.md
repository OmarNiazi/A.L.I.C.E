# Console App

`com.alice.ui.ConsoleApp` — text-based interactive runner. Used while the JavaFX GUI is being built (see [docs/handover/gui-handover-checklist.md](../handover/gui-handover-checklist.md)). Will eventually be retired.

---

## Why it exists

The JavaFX UI is being implemented by Umer in parallel with the backend. To verify auth and use-case service logic without waiting for the GUI, `ConsoleApp` drives the same services from a `Scanner`/`System.out` shell.

Architectural payoff: anything `ConsoleApp` calls (`AuthService`, `ShipmentService`, future UC services, etc.) is UI-agnostic. When the GUI lands, its controllers call the same service methods — no service-layer changes required.

---

## How to run

### Via Maven wrapper

```bash
cd src/alice
.\mvnw exec:java "-Dexec.mainClass=com.alice.ui.ConsoleApp"
```

### Via IntelliJ

Right-click [`ConsoleApp.java`](../../src/alice/src/main/java/com/alice/ui/ConsoleApp.java) → **Run 'ConsoleApp.main()'**. No JavaFX module path required.

---

## What works today

| Action | Status |
|---|---|
| Login (UC-02) | ✅ Done — uses `AuthService.login()` |
| Register (UC-08) | ✅ Done — `AuthService.register()`, prints private key to console, auto-login on success |
| Logout | ✅ Done — `AuthService.logout()`, returns to main menu |
| Role-aware menu | ✅ Skeleton — separate menu per role; all UC options present but stubbed |
| Initiate Shipment (UC-03) | ✅ Done — uses `ShipmentService.initiateShipment()` and `ApiClient` |
| Accept Custody (UC-04) | ✅ Done — calls `CustodyService.acceptCustody()` |
| Confirm Delivery (UC-05) | ✅ Done — calls `DeliveryService.confirmDelivery()` |
| Report Damage (UC-06) | ✅ Done — calls `DamageService.reportDamage()` |
| Get Asset Status (UC-09) | ✅ Done — calls `AssetQueryService.getAssetStatus()` |
| View Audit Trail (UC-10) | ✅ Done — calls `AssetQueryService.getAssetTrail()` |
| Run Integrity Check (UC-11) | ✅ Done — calls `IntegrityService.runIntegrityCheck()` |
| Manage Users (UC-12) | ✅ Done — list users, update role, update status via `UserManagementService` |

Login and registration establish the same 12-hour API bearer session as the JavaFX
client. `ApiClient` attaches the process-memory token to every protected console
operation; logout revokes it remotely on a best-effort basis and always clears local
user, key, and token state. A protected `401` clears the session and requires login
again. The console never supplies a public key as an HTTP authentication credential.

---

## Flow

```
=============================
        A . L . I . C . E
=============================

1. Login
2. Register
0. Exit
> 2

--- Register ---
Username: omar2
Password: ******
Confirm password: ******
Full name: Omar Niazi
Role:
  1. SENDER
  2. COURIER
  3. RECEIVER
> 1

Registering...

==============================
       YOUR PRIVATE KEY
==============================
3082...
==============================
WARNING: Copy this now. It will not be shown again.

Press ENTER to continue...

Auto-login as Omar Niazi [SENDER]

=== SENDER MENU — Omar Niazi ===
1. Initiate Shipment
2. Get Asset Status  [not yet implemented]
3. View Audit Trail  [not yet implemented]
0. Logout
>

--- Initiate Shipment (UC-03) ---
Enter Receiver's Public Key: 04cccc...
Enter Shipment Metadata (e.g. {"item":"Laptop"}): {"item":"Laptop"}
Enter your Private Key (Hex) to sign the transaction: 3041...
Processing...

SUCCESS: Shipment Initiated!
Asset ID: 87593cb4-a476-48dd-bdac-1bad0b10862a
```

Logging out returns to the main menu, where the user can log back in (or as someone else).

---

## Adding behaviour to a stubbed menu option

For future UCs, follow the API-backed pattern in [project-design](../project-design.md#api-backed-uc-implementation-pattern). ConsoleApp should collect input, call a service, and print the result. It should not contain DB or blockchain persistence logic.

Generic pattern:

```java
// Before
case "1" -> { /* fallthrough to "[Coming soon]" */ }

// After
case "1" -> doSomeUseCase(user);

private static void doSomeUseCase(User user) {
    System.out.print("Asset ID: ");
    String assetId = sc.nextLine().trim();

    try {
        String result = someService.perform(user, assetId);
        System.out.println("Done: " + result);
    } catch (Exception e) {
        System.out.println("Failed: " + e.getMessage());
    }
}
```

See [docs/how-to-add-a-uc.md](../how-to-add-a-uc.md) for the full per-UC recipe.

---

## What `ConsoleApp` is NOT

- **Not a long-lived UI.** It will be retired or shelved when the JavaFX GUI is feature-complete.
- **Not a place for business logic.** Every action delegates to a service. If you find yourself writing a calculation in `ConsoleApp`, it belongs in a service.
- **Not used in tests.** The console runner is verified manually. The services it calls have integration tests.

---

## Retiring this file

When the JavaFX GUI implements all UCs:

1. Delete or move `ConsoleApp.java` (we may keep it as a debug tool — decision deferred).
2. Update [docs/areas/java-setup.md](java-setup.md) to remove the `ConsoleApp` entry from the screens table.
3. Mark this file as *Deprecated* — keep for historical context.
