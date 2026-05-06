package com.alice.api.dto;

public record CustodyRequest(
    String assetId,
    String fromPK,
    String toPK,
    long timestamp,
    String signature,
    String payload
) {}
