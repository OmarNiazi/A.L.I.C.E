package com.alice.api.util;

import java.util.UUID;

/** Boundary validation shared by API-backed shipment use cases. */
public final class RequestValidation {

    private RequestValidation() {}

    public static void requireAssetId(String assetId) {
        requireText("assetId", assetId, 36);
        try {
            UUID parsed = UUID.fromString(assetId);
            if (!parsed.toString().equalsIgnoreCase(assetId)) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("assetId must be a canonical UUID");
        }
    }

    public static void requirePublicKey(String label, String publicKey) {
        requireText(label, publicKey, 200);
    }

    public static void requireSignedPayload(long timestamp, String signature, String payload) {
        if (timestamp <= 0) {
            throw new IllegalArgumentException("timestamp must be positive");
        }
        requireText("signature", signature, 512);
        requireText("payload", payload, 1_000_000);
    }

    public static void requireDamageDescription(String description) {
        requireText("damageDescription", description, 500);
    }

    public static void requireDeliveryStatus(String status) {
        if (!"DELIVERED".equals(status) && !"DELIVERED_DAMAGED".equals(status)) {
            throw new IllegalArgumentException(
                "deliveryStatus must be DELIVERED or DELIVERED_DAMAGED");
        }
    }

    public static void requireText(String label, String value, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                label + " must not exceed " + maxLength + " characters");
        }
    }
}
