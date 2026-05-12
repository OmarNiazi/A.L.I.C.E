package com.alice.api.dto;

import java.util.List;

public record AdminDashboardResponse(
    int blockHeight,
    int blocksToday,
    int activeAssets,
    int inTransitAssets,
    int deliveredAssets,
    int registeredUsers,
    int adminUsers,
    String lastIntegrityResult,
    int lastIntegrityBlocks,
    long lastIntegrityAt,
    int pendingDamageReports,
    String databaseName,
    List<DashboardLedgerEntry> recentLedger,
    List<DashboardBlockEntry> chainTip
) {
    public record DashboardLedgerEntry(
        int blockHeight,
        String txType,
        String assetId,
        String senderName,
        String receiverName,
        long txTimestamp,
        String status,
        String txHash,
        String blockHash
    ) {}

    public record DashboardBlockEntry(
        int blockHeight,
        String blockHash,
        long blockTimestamp
    ) {}
}
