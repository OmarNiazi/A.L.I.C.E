package com.alice.api.dto;

import java.util.List;

public record CourierDashboardResponse(
    int heldCount,
    int pickupReadyCount,
    int deliveryTotalCount,
    int damagedCount,
    String latestDamagedAssetId,
    List<PackageRow> recentPackages
) {
    public record PackageRow(
        String assetId,
        String senderName,
        String receiverName,
        String currentStatus,
        long lastUpdated,
        int blockHeight
    ) {}
}
