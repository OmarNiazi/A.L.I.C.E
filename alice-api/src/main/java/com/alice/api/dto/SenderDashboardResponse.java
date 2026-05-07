package com.alice.api.dto;

import java.util.List;

public record SenderDashboardResponse(
    int totalShipments,
    int inTransit,
    int delivered,
    int damageReports,
    int awaitingCourier,
    int signedTxCount,
    List<AssetStatusResponse> activeShipments
) {}
