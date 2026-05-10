package com.alice.api.dto;

import java.util.List;

public record SenderDashboardResponse(
    int totalShipments,
    int inTransitCount,
    int deliveredCount,
    int damageReportCount,
    String damageReportAssetId,
    int awaitingAcceptanceCount,
    List<ShipmentRow> recentShipments
) {
    public record ShipmentRow(
        String assetId,
        String receiverName,
        String currentHolderName,
        String currentStatus,
        long genesisTimestamp,
        int blockHeight
    ) {}
}
