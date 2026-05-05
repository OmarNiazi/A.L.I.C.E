# Authentication — Architecture & Implementation

## Overview
Two separate concerns — see [ADR-001](../decisions/ADR-001-two-layer-authentication.md) and [ADR-002](../decisions/ADR-002-hybrid-auth-password-plus-keypair.md) for full rationale.

| Layer | What | Where |
|---|---|---|
| DB connection | Azure SQL admin login `alice-admin` (or local `alice_app`) — credentials in `config.properties` | `DBConnection.java` |
| User identity | Username + password | `AuthService` → `UserDAO` → `Users` table |
| Blockchain identity | EC key pair (`secp256r1`) | `CryptoUtil`, private key saved to file (or printed in console) |

## Login Flow
```
LoginController.onLogin()    OR    ConsoleApp.doLogin()
  → AuthService.login(username, password)
      → CryptoUtil.sha256(password)            // hash the password
      → UserDAO.login(username, hash)          // calls sp_LoginUser
          → returns User or null
      → AuthService.currentUser = user (if not null)
  → Navigation:
      JavaFX: App.loadScene("<role>_dashboard.fxml")
      Console: roleMenu(user)
```

## Registration Flow
```
RegisterController.onRegister()    OR    ConsoleApp.doRegister()
  → AuthService.register(username, password, name, role)
      → UserDAO.usernameExists(username)        // reject duplicates → IllegalArgumentException
      → CryptoUtil.generateKeyPair()            // EC secp256r1
      → CryptoUtil.publicKeyToHex()             // truncated to 130 chars
      → CryptoUtil.sha256(password)
      → UserDAO.register(pk, username, hash, name, role)
      → AuthService.currentPrivateKeyHex = privateKey
      → AuthService.currentUser = new User(...)   // auto-login: register() sets currentUser
  → Private key delivery:
      JavaFX:  RegisterController prompts FileChooser → saves .txt
      Console: ConsoleApp prints the key, user copies it manually
  → Auto-login routes to the user's role menu / dashboard
```

## Session State
`AuthService` holds the logged-in user as static fields (single-user desktop app):

```java
AuthService.getCurrentUser()       // → User (null if not logged in)
AuthService.getCurrentPrivateKey() // → hex string (set by register(); cleared by logout())
AuthService.logout()               // → clears both fields
```

All controllers and `ConsoleApp` access the current user via `AuthService.getCurrentUser()`.

`register()` sets `currentUser` itself, so the auto-login flow does NOT need a second `login()` call after registration.

## Key Classes
| Class | Package | Responsibility |
|---|---|---|
| `User` | `model` | Immutable POJO: publicKey, username, friendlyName, Role enum |
| `CryptoUtil` | `blockchain` | sha256(), generateKeyPair(), publicKeyToHex(), privateKeyToHex(), sign(), verify() |
| `UserDAO` | `db` | login() (calls `sp_LoginUser`), register(), usernameExists() |
| `AuthService` | `service` | Orchestrates login/register, owns session state, sets `currentUser` on both login and register |
| `LoginController` | `ui` | Handles login.fxml events |
| `RegisterController` | `ui` | Handles register.fxml events, FileChooser save |
| `ConsoleApp` | `ui` | Text-based runner — same auth flow without JavaFX |

## Role-Based Navigation
After login, `LoginController.navigateToDashboard()` (JavaFX) or `ConsoleApp.roleMenu()` (console) routes by role:

```java
// JavaFX
ADMIN    → admin_dashboard.fxml
SENDER   → sender_dashboard.fxml
COURIER  → courier_dashboard.fxml
RECEIVER → receiver_dashboard.fxml

// Console
ADMIN    → adminMenu()
SENDER   → senderMenu()
COURIER  → courierMenu()
RECEIVER → receiverMenu()
```

JavaFX dashboards currently use a placeholder `DashboardController`. Each will get its own controller as features land.

`ADMIN` is intentionally **not selectable** in the registration form — admins are seeded into the DB. This matches the project's "3 admins are the developers" model.

## Password Convention
- Algorithm: SHA-256
- Storage: lowercase 64-char hex string
- Column: `Users.password_hash VARCHAR(64)`
- No salt currently — acceptable for semester scope (see [ADR-003](../decisions/ADR-003-sha256-password-hashing.md))

## Key Pair Convention
- Algorithm: EC `secp256r1` (P-256). Note: the original design referenced `secp256k1` (Bitcoin's curve); we use `secp256r1` because it's supported by JDK SunEC by default.
- Public key: hex-encoded DER format, truncated to 130 chars, stored as `Users.public_key VARCHAR(130) PRIMARY KEY`
- Private key: hex-encoded DER format. JavaFX flow saves it to a `.txt` file via `FileChooser`. Console flow prints it to stdout — user copies it manually.
- Private keys are NEVER stored in the DB.
- Used for: signing blockchain transactions (custody transfer, delivery confirmation, damage report).

## Lost private key — no recovery
Per [ADR-002](../decisions/ADR-002-hybrid-auth-password-plus-keypair.md), there is no recovery flow. The user can still log in (username + password works) but cannot sign transactions.

For local dev, the practical fix is to delete the user row and re-register — see [troubleshooting.md](../troubleshooting.md#registered-a-user-but-lost-the-private-key-file).

## Tests

Integration tests in [`AuthServiceTest`](../../src/alice/src/test/java/com/alice/service/AuthServiceTest.java):

- Login: valid creds, wrong password, nonexistent user, sets currentUser, doesn't set on failure
- Register: valid → can log in, duplicate username → IllegalArgumentException, sets currentUser, sets privateKey
- Logout: clears currentUser, clears privateKey

Run with `.\mvnw test "-Dtest=AuthServiceTest" "-Dgroups=integration"`.
