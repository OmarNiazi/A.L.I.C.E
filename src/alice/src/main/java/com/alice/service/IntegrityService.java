package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class IntegrityService {

    private final ApiClient apiClient;

    public IntegrityService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.IntegrityCheckResult runIntegrityCheck() throws IOException {
        return apiClient.runIntegrityCheck();
    }

    public List<ApiClient.IntegrityHistoryResult> getHistory() throws IOException {
        return apiClient.getIntegrityHistory();
    }
}
