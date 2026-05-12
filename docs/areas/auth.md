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
      → UserDAO.login(username, hash)          // calls sp_LoginUser (active accounts only)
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
      → CryptoUtil.publicKeyToHex()             // 182-char X.509 DER hex, no truncation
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
| `UserDAO` | `db` | login() (calls `sp_LoginUser`, active accounts only), register(), usernameExists() |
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
- Public key: hex-encoded X.509 DER format, full-length 182 chars, stored as `Users.public_key VARCHAR(200) PRIMARY KEY` (18-char margin)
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

---

## REST API Auth (alice-api)

The `alice-api` module exposes the same login/register logic over HTTP for desktop clients that cannot whitelist Azure SQL. The API auth layer is **stateless** — no `currentUser` field exists on the server side.

### API Login Flow
```
Desktop ApiClient.login(username, password)
  → POST /api/auth/login  { "username": "...", "password": "..." }
      → AuthService.login()
          → CryptoUtil.sha256(password)
          → UserDAO.login() → sp_LoginUser (active accounts only)
      → 200 UserResponse | 401 | 500
  → Desktop stores User locally (replaces AuthService.currentUser)
```

### API Register Flow
```
Desktop ApiClient.register(username, password, name, role)
  → POST /api/auth/register  { "username": "...", "password": "...", "friendlyName": "...", "role": "..." }
      → AuthService.register()
          → UserDAO.usernameExists()
          → CryptoUtil.generateKeyPair()       // secp256r1
          → CryptoUtil.sha256(password)
          → UserDAO.register() → INSERT INTO Users
      → 200 RegisterResponse (includes privateKey) | 400 | 500
  → Desktop saves privateKey, stores User locally
```

### Key differences from desktop AuthService

| Aspect | Desktop AuthService | API AuthService |
|---|---|---|
| Session state | `static currentUser` field | None — stateless |
| Called by | JavaFX controllers / ConsoleApp | HTTP clients (future ApiClient.java) |
| Transport | Direct method call | HTTP/JSON |
| `ADMIN` registration | Blocked in UI | Blocked in API (role rejected) |

Full endpoint reference: [docs/areas/api.md](api.md).
