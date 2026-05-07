package com.alice.api.dto;

public record AuditEntryResponse(
    String assetId,
    long txId,
    int blockHeight,
    int sequenceInBlock,
    String txType,
    long txTimestamp,
    String senderPK,
    String senderName,
    String receiverPK,
    String receiverName,
    String signature,
    String txHash,
    String blockHash,
    long blockTimestamp
) {}
