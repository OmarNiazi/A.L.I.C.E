package com.alice.api.dto;

public record DeliveryRequest(
    String assetId,
    String receiverPK,
    String deliveryStatus,
    long timestamp,
    String signature,
    String payload
) {}
