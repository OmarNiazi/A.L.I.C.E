# ADR-002: Hybrid Authentication — Username/Password + EC Key Pair

**Date:** 2026-05-04
**Status:** Accepted
**Owner:** Omar Niazi
**Module/Area:** Authentication / Blockchain

## Context
A.L.I.C.E is a blockchain-based system where every participant has a cryptographic identity (public/private key pair). However, asking users to "log in with their private key file" is unfamiliar and error-prone for a desktop app. The team wanted both blockchain-grade identity AND a familiar login experience.

## Decision
Split the two concerns:

- **Login (UX):** Username + password. Checked against `Users` table (`username`, `password_hash` columns). Familiar, low friction.
- **Blockchain identity:** EC key pair (secp256k1). Generated automatically at registration. Public key is the primary key in `Users` table. Private key is saved to a `.txt` file the user downloads at registration. Used for signing transactions (custody transfers, delivery confirmations), not for login.

Registration flow:
1. User fills in name, username, password, role
2. Java generates EC key pair
3. Public key + username + hashed password stored in DB
4. User is prompted to save their private key file
5. Private key is never stored in DB

## Justification
Pure key-pair login (like a crypto wallet) is correct for a blockchain system but unusable without a hardware key store or browser extension. Username/password bridges the usability gap while preserving the blockchain identity model for transaction integrity.

## Alternatives Considered
| Alternative | Why rejected |
|---|---|
| Private key file only for login | Too unfamiliar; loses file = loses access permanently |
| Username/password only, no key pair | Breaks blockchain signing — transactions need a cryptographic signature |
| Certificate-based login | Overkill for a semester project; requires PKI infrastructure |

## Consequences
- **Easier:** Familiar login UX; no blockchain knowledge required to use the app
- **Easier:** Key pair is still available for transaction signing when needed
- **Harder:** User must not lose their private key file — losing it means they cannot sign transactions (though they can still log in)
- **Note:** Private key re-generation / account recovery is not implemented
