# Authentication — Architecture & Implementation

## Overview

Authentication has three separate credentials. See
[ADR-001](../decisions/ADR-001-two-layer-authentication.md),
[ADR-002](../decisions/ADR-002-hybrid-auth-password-plus-keypair.md), and
[ADR-004](../decisions/ADR-004-server-issued-bearer-sessions-and-bcrypt.md).

| Layer | Credential | Purpose |
|---|---|---|
| Database connection | Azure SQL service login, configured only on `alice-api` and in local integration-test configuration | JDBC connection to Azure SQL |
| API user authentication | Username/password followed by an opaque bearer token | Establishes the caller for every protected HTTP request |
| Blockchain identity | EC `secp256r1` key pair | Signs ledger transactions locally; the private key never goes to the API |

Desktop production flows do not authenticate to Azure SQL directly. They call
`alice-api`, which authenticates the user and performs JDBC work server-side.

## Password Storage and Migration

- New registrations use standard BCrypt, including a per-password salt. The API
  accepts passwords from 6 characters through 72 UTF-8 bytes, BCrypt's input limit.
- `Users.password_hash` is `VARCHAR(255)` so it can hold BCrypt encodings.
- Existing 64-character SHA-256 hashes are legacy-only compatibility data under
  superseded [ADR-003](../decisions/ADR-003-sha256-password-hashing.md).
- On a successful legacy login, the API verifies the SHA-256 hash and immediately
  replaces it with an adaptive BCrypt representation. Passwords within BCrypt's
  input limit become standard BCrypt; longer historical passwords remain usable via
  a versioned `{bcrypt-sha256}` representation that BCrypt-wraps their SHA-256 digest.
- A failed login never upgrades the row.
- Self-registration accepts `SENDER`, `COURIER`, or `RECEIVER`; an existing active
  administrator may promote an account afterward.

## Bearer Session Contract

After successful login or registration, the API creates a database-backed session:

- The access token contains 256 random bits and is Base64URL encoded without padding.
- Only `SHA-256(accessToken)` is stored in `AuthenticationSession`; the raw token is
  returned once and lives only in desktop process memory.
- `expiresAt` is an epoch-second value exactly 12 hours after issuance.
- Spring Security uses `SessionCreationPolicy.STATELESS`: no servlet `HttpSession` is
  created. A filter authenticates each request against the database-backed bearer
  session.
- Only `POST /api/auth/login` and `POST /api/auth/register` are public. Every other
  API route requires `Authorization: Bearer <accessToken>`.
- The session lookup joins the current `Users` row and requires both an unexpired,
  active session and an `ACTIVE` account. Current role/status therefore take effect
  immediately rather than relying on the role snapshot stored for audit.
- Missing, malformed, expired, revoked, or inactive sessions return `401`.
  Authenticated users who lack permission for an operation return `403`.
- `POST /api/auth/logout` revokes the current session and returns `204`.

Controllers derive identity from `SessionPrincipal`; they do not accept `callerPK`
or `X-Caller-PK`. Signed mutation DTOs still contain actor public-key fields because
those fields are part of the canonical signed payload, but the declared signer must
match the authenticated principal before any DAO mutation runs.

## Login Flow

```text
LoginController / ConsoleApp
  -> desktop AuthService.login(username, password)
  -> ApiClient POST /api/auth/login                         (public)
  -> API AuthService finds ACTIVE user by username
     -> BCrypt verify
     -> or legacy SHA-256 verify + atomic adaptive BCrypt upgrade
  -> SessionService issues 256-bit token, stores only its SHA-256 hash
  <- 200 { user, accessToken, expiresAt } | 401 | 500
  -> desktop stores User and bearer token in process memory
  -> desktop optionally decrypts the matching local signing key with the password
  -> role dashboard
```

The `200` response shape is:

```json
{
  "user": {
    "publicKey": "3059...",
    "username": "example",
    "friendlyName": "Example User",
    "role": "SENDER",
    "accountStatus": "ACTIVE"
  },
  "accessToken": "<opaque-base64url-token>",
  "expiresAt": 1784123456
}
```

## Registration Flow

```text
RegisterController / ConsoleApp
  -> desktop AuthService.register(username, password, name, role)
  -> ApiClient POST /api/auth/register                      (public)
  -> API validates input and rejects duplicate username
  -> API generates EC secp256r1 key pair
  -> API stores public key + standard BCrypt password encoding
  -> SessionService issues a bearer session in the same Spring transaction
  <- 200 { user, privateKey, accessToken, expiresAt } | 400 | 500
  -> desktop caches User, token, and one-time private key
  -> desktop saves encrypted local key and requires a manual backup
```

The API/database never stores the private key. Registration is an authenticated
session immediately, although the current JavaFX wizard logs out after the mandatory
backup step and returns to the login screen.

## Desktop Session State

The single-user desktop process keeps three independent values:

```java
AuthService.getCurrentUser()       // UI identity, null when signed out
AuthService.getCurrentPrivateKey() // local signing key, never an API credential
BearerTokenStore                   // opaque API token + epoch-second expiry
```

All `ApiClient` instances share `BearerTokenStore`. Protected helpers attach the
`Authorization` header automatically. The token is never written to preferences,
configuration, logs, or the private-key store. A local expiry check or any protected
API `401` clears the token and raises `SessionExpiredException`; controllers route the
user back to login. Explicit logout attempts server revocation without delaying local
cleanup, then clears the user, signing key, and token immediately.

The login “Remember username” option stores only the username in Java Preferences.
It does not persist the password or bearer token.

## Signing-Key Lifecycle

- Registration receives the private key once and stores an AES-256-GCM encrypted,
  per-account copy under `~/.alice/keys/`, plus a manual `.key` backup.
- Login uses the password to decrypt the matching local key, verifies that it derives
  the authenticated public key, and caches it for that desktop session.
- Profile may load a `.key` or `.txt` backup, verify it, and cache it for the session.
- Transaction screens sign locally. The API receives the canonical payload,
  signature, and public actor fields, never the private key.
- Losing both encrypted and manual copies does not prevent username/password login,
  but it prevents that wallet from signing new ledger transactions. There is no
  server-side private-key recovery flow.

## Role-Based Navigation

```text
ADMIN    -> admin_dashboard.fxml
SENDER   -> sender_dashboard.fxml
COURIER  -> courier_dashboard.fxml
RECEIVER -> receiver_dashboard.fxml
```

Navigation visibility is only UX. The API independently authorizes every request
using the live principal role, account status, shipment-party rules, and signed-actor
matching where applicable.

## Key Classes

| Class | Module | Responsibility |
|---|---|---|
| `BearerAuthenticationFilter` / `SecurityConfig` | API | Parse bearer header and require authentication on protected routes |
| `SessionService` / `AuthenticationSessionDAO` | API | Issue, hash, resolve, expire, and revoke bearer sessions |
| API `AuthService` / `UserDAO` | API | BCrypt login/register, input limits, and legacy SHA-256 adaptive upgrade |
| `SessionPrincipal` | API | Authenticated session ID plus live public key, role, and account state |
| `ApiClient` / `BearerTokenStore` | Desktop | Attach token, detect expiry/401, keep token in process memory only |
| Desktop `AuthService` | Desktop | Own current UI user/signing key and coordinate login/register/logout |
| `KeyStoreService` | Desktop | Encrypt/decrypt local private-key copies |

Full HTTP details are in [api.md](api.md); the database columns are in
[data-model.md](../data-model.md).
