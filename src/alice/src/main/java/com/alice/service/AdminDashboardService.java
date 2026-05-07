package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;

public class AdminDashboardService {

    private final ApiClient apiClient;

    public AdminDashboardService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.AdminDashboardResult getDashboard(String callerPK) throws IOException {
        return apiClient.getAdminDashboard(callerPK);
    }
}
