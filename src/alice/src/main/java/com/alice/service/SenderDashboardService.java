package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class SenderDashboardService {

    private final ApiClient apiClient;

    public SenderDashboardService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.SenderDashboardResult getDashboard() throws IOException {
        return apiClient.getSenderDashboard();
    }

    public List<ApiClient.SenderShipmentRowResult> getShipments() throws IOException {
        return apiClient.getSenderShipments();
    }
}
