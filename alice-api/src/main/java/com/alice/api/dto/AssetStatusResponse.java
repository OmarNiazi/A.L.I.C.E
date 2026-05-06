package com.alice.api.dto;

public record AssetStatusResponse(
    String assetId,
    String currentStatus,
    boolean damaged,
    String currentHolderPK,
    String holderName,
    String senderPK,
    String senderName,
    String receiverPK,
    String receiverName,
    String metadataJson,
    long genesisTimestamp,
    long lastUpdated
) {}
