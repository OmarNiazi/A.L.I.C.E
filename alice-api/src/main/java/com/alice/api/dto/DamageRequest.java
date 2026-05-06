package com.alice.api.dto;

public record DamageRequest(
    String assetId,
    String reporterPK,
    String damageDescription,
    long   timestamp,
    String signature,
    String payload
) {}
