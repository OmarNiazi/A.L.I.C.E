package com.alice.api.dto;

import java.util.List;

public record ReceiverDashboardResponse(
    int incomingCount,
    int inTransitCount,
    int deliveredCount,
    int damagedCount,
    int awaitingDeliveryCount,
    List<PackageRow> recentPackages
) {
    public record PackageRow(
        String assetId,
        String senderName,
        String currentHolderName,
        String currentStatus,
        long lastUpdated,
        int blockHeight
    ) {}
}
