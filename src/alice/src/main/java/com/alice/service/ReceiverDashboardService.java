package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;

public class ReceiverDashboardService {

    private final ApiClient apiClient;

    public ReceiverDashboardService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.ReceiverDashboardResult getDashboard() throws IOException {
        return apiClient.getReceiverDashboard();
    }
}
