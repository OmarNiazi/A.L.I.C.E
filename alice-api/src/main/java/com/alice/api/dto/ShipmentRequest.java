package com.alice.api.dto;

public record ShipmentRequest(
    String assetId,
    String senderPK,
    String receiverPK,
    String metadataJson,
    long timestamp,
    String signature,
    String payload
) {}

