package com.alice.api.util;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("unit")
class RequestValidationTest {

    @Test
    void requireAssetId_canonicalUuid_isAllowed() {
        assertDoesNotThrow(() -> RequestValidation.requireAssetId(
            "550e8400-e29b-41d4-a716-446655440000"));
    }

    @Test
    void requireAssetId_invalidOrNonCanonicalValue_isRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requireAssetId("not-a-uuid"));
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requireAssetId("1-1-1-1-1"));
    }

    @Test
    void requirePublicKey_blankOrOversizedValue_isRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requirePublicKey("callerPK", " "));
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requirePublicKey("callerPK", "x".repeat(201)));
    }

    @Test
    void requireSignedPayload_missingOrOversizedFields_areRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requireSignedPayload(0, "sig", "payload"));
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requireSignedPayload(1, "", "payload"));
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requireSignedPayload(1, "x".repeat(513), "payload"));
    }

    @Test
    void requireDamageDescription_databaseWidthIsEnforced() {
        assertDoesNotThrow(() ->
            RequestValidation.requireDamageDescription("x".repeat(500)));
        assertThrows(IllegalArgumentException.class, () ->
            RequestValidation.requireDamageDescription("x".repeat(501)));
    }

    @Test
    void requireDeliveryStatus_onlyTerminalStatusesAreAllowed() {
        assertDoesNotThrow(() -> RequestValidation.requireDeliveryStatus("DELIVERED"));
        assertDoesNotThrow(() -> RequestValidation.requireDeliveryStatus("DELIVERED_DAMAGED"));
        assertThrows(IllegalArgumentException.class,
            () -> RequestValidation.requireDeliveryStatus("DAMAGED"));
    }
}
