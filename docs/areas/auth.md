# Authentication — Architecture & Implementation

## Overview
Two separate concerns — see ADR-001 and ADR-002 for full rationale.

| Layer | What | Where |
|---|---|---|
| DB connection | Service account `alice_app` | `DBConnection.java` |
| User identity | Username + password | `AuthService` → `UserDAO` → `Users` table |
| Blockchain identity | EC key pair (secp256k1) | `CryptoUtil`, private key saved to file |

## Login Flow
```
LoginController.onLogin()
  → AuthService.login(username, password)
      → CryptoUtil.sha256(password)           // hash the password
      → UserDAO.login(username, hash)          // calls sp_LoginUser
          → returns User or null
  → if User != null: AuthService.currentUser = user
  → App.loadScene("<role>_dashboard.fxml")    // role-based routing
```

## Registration Flow
```
RegisterController.onRegister()
  → AuthService.register(username, password, name, role)
      → UserDAO.usernameExists(username)       // reject duplicates
      → CryptoUtil.generateKeyPair()           // EC secp256k1
      → CryptoUtil.publicKeyToHex()            // truncated to 130 chars
      → CryptoUtil.sha256(password)
      → UserDAO.register(pk, username, hash, name, role)
      → AuthService.currentPrivateKeyHex = privateKey
  → RegisterController prompts FileChooser    // user saves private key .txt
```

## Session State
`AuthService` holds the logged-in user as a static field:
```java
AuthService.getCurrentUser()       // → User (null if not logged in)
AuthService.getCurrentPrivateKey() // → hex string (available right after register)
AuthService.logout()               // → clears both fields
```

All controllers access the current user via `AuthService.getCurrentUser()`.

## Key Classes
| Class | Package | Responsibility |
|---|---|---|
| `User` | `model` | Immutable POJO: publicKey, username, friendlyName, Role enum |
| `CryptoUtil` | `blockchain` | sha256(), generateKeyPair(), publicKeyToHex(), privateKeyToHex() |
| `UserDAO` | `db` | login(), register(), usernameExists() — raw SQL/stored proc calls |
| `AuthService` | `service` | Orchestrates login/register, owns session state |
| `LoginController` | `ui` | Handles login.fxml events |
| `RegisterController` | `ui` | Handles register.fxml events, triggers file save |

## Role-Based Navigation
After login, `LoginController.navigateToDashboard()` routes by role:
```java
ADMIN    → admin_dashboard.fxml
SENDER   → sender_dashboard.fxml
COURIER  → courier_dashboard.fxml
RECEIVER → receiver_dashboard.fxml
```
All dashboard FXMLs currently use `DashboardController` (placeholder). Each will get its own controller as features are built.

## Password Convention
- Algorithm: SHA-256
- Storage: lowercase 64-char hex string
- Column: `Users.password_hash VARCHAR(64)`
- No salt currently — acceptable for semester scope (see ADR-003)

## Key Pair Convention
- Algorithm: EC secp256k1
- Public key: hex-encoded DER format, truncated to 130 chars, stored as `Users.public_key VARCHAR(130) PRIMARY KEY`
- Private key: hex-encoded DER format, saved to user's `.txt` file, NEVER stored in DB
- Used for: signing blockchain transactions (not implemented yet — placeholder for custody transfer, delivery confirmation)
