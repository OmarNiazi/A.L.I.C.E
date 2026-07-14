package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;

public class CourierDashboardService {

    private final ApiClient apiClient;

    public CourierDashboardService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.CourierDashboardResult getDashboard() throws IOException {
        return apiClient.getCourierDashboard();
    }
}
