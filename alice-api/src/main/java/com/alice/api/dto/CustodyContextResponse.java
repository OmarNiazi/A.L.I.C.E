package com.alice.api.dto;

public record CustodyContextResponse(
    String assetId,
    String currentStatus,
    String currentHolderPK,
    String holderName,
    String senderName,
    String receiverName
) {}
