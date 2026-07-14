package com.alice.api.security;

import java.util.UUID;

/** Authenticated identity resolved from an opaque bearer session. */
public record SessionPrincipal(
    UUID sessionId,
    String publicKey,
    String username,
    String friendlyName,
    String role,
    long expiresAt
) {
    /**
     * Signed transaction requests retain their actor key as ledger data. This
     * check prevents a valid session from submitting a transaction attributed
     * to a different signer.
     */
    public void requireSigner(String claimedPublicKey, String fieldName) {
        if (claimedPublicKey == null || !publicKey.equals(claimedPublicKey)) {
            throw new SecurityException(
                "Authenticated user does not match transaction signer " + fieldName);
        }
    }
}
