package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;

public class SenderDashboardService {

    private final ApiClient apiClient;

    public SenderDashboardService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.SenderDashboardResult getDashboard(String callerPK) throws IOException {
        return apiClient.getSenderDashboard(callerPK);
    }
}
