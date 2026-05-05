# Console App

`com.alice.ui.ConsoleApp` — text-based interactive runner. Used while the JavaFX GUI is being built (see [docs/handover/gui-handover-checklist.md](../handover/gui-handover-checklist.md)). Will eventually be retired.

---

## Why it exists

The JavaFX UI is being implemented by Umer in parallel with the backend. To verify the auth flow + service-layer business logic without waiting for the GUI, `ConsoleApp` drives the same services from a `Scanner`/`System.out` shell.

Architectural payoff: anything `ConsoleApp` calls (`AuthService`, `UserDAO`, future `ShipmentService`, etc.) is inherently UI-agnostic. When the GUI lands, its controllers call the same methods — no service-layer changes required.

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
| Initiate Shipment (UC-03) | ⏳ Stub `[Coming soon]` |
| Accept Custody (UC-04) | ⏳ Stub |
| Confirm Delivery (UC-05) | ⏳ Stub |
| Report Damage (UC-06) | ⏳ Stub |
| Get Asset Status (UC-09) | ⏳ Stub |
| View Audit Trail (UC-10) | ⏳ Stub |
| Run Integrity Check (UC-11) | ⏳ Stub |
| Manage Users (UC-12) | ⏳ Stub |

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
1. Initiate Shipment [not yet implemented]
2. Get Asset Status  [not yet implemented]
3. View Audit Trail  [not yet implemented]
0. Logout
>
```

Logging out returns to the main menu, where the user can log back in (or as someone else).

---

## Adding behaviour to a stubbed menu option

Walk-through for UC-03 (sender menu, option 1):

```java
// Before
case "1" -> { /* fallthrough to "[Coming soon]" */ }

// After
case "1" -> doInitiateShipment(user);

private static void doInitiateShipment(User user) {
    System.out.print("Receiver public key: ");
    String receiverPK = sc.nextLine().trim();
    System.out.print("Metadata JSON: ");
    String metadata  = sc.nextLine();
    System.out.print("Path to your private-key file: ");
    String keyPath   = sc.nextLine().trim();

    try {
        PrivateKey priv = CryptoUtil.hexToPrivateKey(Files.readString(Path.of(keyPath)).strip());
        ShipmentAsset asset = shipmentService.initiateShipment(
            user.getPublicKey(), receiverPK, metadata, priv
        );
        System.out.println("Shipment created. Asset ID: " + asset.getAssetId());
    } catch (Exception e) {
        System.out.println("Failed: " + e.getMessage());
    }
}
```

(Wire `shipmentService` once as a static field at the top of `ConsoleApp`.)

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
