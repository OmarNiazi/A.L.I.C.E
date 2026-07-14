package com.alice.api.controller;

import com.alice.api.security.SessionPrincipal;

import java.util.UUID;

final class TestSessionPrincipals {

    private TestSessionPrincipals() {}

    static SessionPrincipal principal(String publicKey) {
        return new SessionPrincipal(
            UUID.nameUUIDFromBytes(publicKey.getBytes()),
            publicKey,
            "test-user",
            "Test User",
            "ADMIN",
            4_102_444_800L
        );
    }
}
