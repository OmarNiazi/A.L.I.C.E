package com.alice.api.dto;

public record SenderShipmentResponse(
    String assetId,
    String receiverName,
    String currentHolderName,
    String currentStatus,
    long genesisTimestamp,
    int blockHeight
) {}
