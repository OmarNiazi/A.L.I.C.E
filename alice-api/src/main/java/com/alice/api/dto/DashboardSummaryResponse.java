package com.alice.api.dto;

import java.util.List;

public record DashboardSummaryResponse(
    int blockHeight,
    int blocksToday,
    int activeAssets,
    int inTransit,
    int delivered,
    int totalUsers,
    int adminUsers,
    String lastIntegrityResult,
    long lastIntegrityTime,
    int lastIntegrityBlocks,
    List<AuditEntryResponse> recentActivity,
    List<BlockResponse> chainTip
) {
    public record BlockResponse(
        int height,
        String hash,
        long timestamp
    ) {}
}
