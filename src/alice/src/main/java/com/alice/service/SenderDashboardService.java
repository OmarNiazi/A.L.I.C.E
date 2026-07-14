package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class SenderDashboardService {

    private final ApiClient apiClient;

    public SenderDashboardService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.SenderDashboardResult getDashboard(String callerPK) throws IOException {
        return apiClient.getSenderDashboard(callerPK);
    }

    public List<ApiClient.SenderShipmentRowResult> getShipments(String callerPK)
            throws IOException {
        return apiClient.getSenderShipments(callerPK);
    }
}
