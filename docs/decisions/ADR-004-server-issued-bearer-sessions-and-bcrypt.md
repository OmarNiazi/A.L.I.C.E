# ADR-004: Server-Issued Bearer Sessions and BCrypt

**Date:** 2026-07-15
**Status:** Accepted
**Owner:** Omar Niazi
**Module/Area:** Authentication / REST API

## Context

The REST API originally accepted a public key in a `callerPK` query parameter or
`X-Caller-PK` header and treated that value as the caller's identity. Public keys
are directory data, so any client could impersonate another user, including an
administrator. Login returned user metadata but no credential for subsequent
requests. Passwords were also stored as unsalted SHA-256 hashes under ADR-003.

These constraints are unacceptable once the API and desktop client are distributed
publicly.

## Decision

The API issues an opaque bearer token after successful login or registration:

- Tokens contain 256 random bits and are Base64URL encoded without padding.
- Only the SHA-256 token hash is stored in `AuthenticationSession`; the raw token
  exists only in the API response and the desktop process memory.
- Sessions expire after 12 hours and can be revoked by logout.
- Authentication resolves the token hash against an unexpired, active session joined
  to the current `Users` row. Suspensions and role changes therefore apply immediately.
- Spring Security runs statelessly. Only login and registration are public; every
  other API route requires `Authorization: Bearer <token>`.
- Controllers derive the caller public key from the authenticated principal. They do
  not accept identity from query parameters or headers.
- Ledger transaction public-key fields remain in signed payloads. The authenticated
  principal must equal the transaction signer before any DAO mutation runs.

New passwords are encoded with standard BCrypt and capped at 72 UTF-8 bytes. A
successful login using a legacy 64-character SHA-256 hash upgrades that row to an
adaptive BCrypt representation immediately. Historical passwords beyond BCrypt's
input limit use a versioned `{bcrypt-sha256}` representation (BCrypt over their
SHA-256 digest), allowing a non-disruptive migration of existing accounts.

Registration inserts the account and its initial bearer session in one Spring
transaction. A session-insert failure rolls back account creation, preventing loss
of the one-time private key behind a partial registration.

## Justification

Opaque database-backed sessions provide revocation, work across API restarts and
multiple instances, require no long-lived JWT signing secret, and reuse the existing
`AuthenticationSession` audit table. Hashing bearer tokens limits damage from a
read-only database leak. Joining the live user row prevents stale role/status claims.

BCrypt supplies a per-password salt and adaptive work factor while Spring Security is
already required for bearer authentication.

## Alternatives Considered

| Alternative | Why rejected |
|---|---|
| Continue trusting `callerPK` | Public keys are not credentials and are deliberately discoverable. |
| Stateless JWT | Adds signing-secret lifecycle and delayed revocation without removing the need to check live account status. |
| In-memory opaque sessions | Sessions disappear on restart and do not work across multiple App Service instances. |
| Sign every HTTP request with the wallet key | Strong but substantially complicates login, replay protection, clock handling, and key-recovery UX. Transaction signatures remain mandatory where ledger integrity requires them. |
| Keep unsalted SHA-256 passwords | Fast hashes make offline guessing inexpensive and the prior semester-only rationale no longer fits public deployment. |

## Consequences

- **Easier:** Identity is established once at login and cannot be selected by request parameters.
- **Easier:** Logout, expiry, suspension, and role changes have immediate server-side effect.
- **Safer:** The database stores neither raw bearer tokens nor new password-equivalent fast hashes.
- **Harder:** Every protected request performs a session/user lookup and clients must handle `401` separately from `403`.
- **Migration:** Existing databases require two nullable session columns, a filtered unique index, a constraint, and a wider password-hash column.
- **Compatibility:** Desktop clients built before ADR-004 cannot call the secured API and must be upgraded.
