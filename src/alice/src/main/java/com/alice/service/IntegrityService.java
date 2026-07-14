package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class IntegrityService {

    private final ApiClient apiClient;

    public IntegrityService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.IntegrityCheckResult runIntegrityCheck(String callerPK) throws IOException {
        return apiClient.runIntegrityCheck(callerPK);
    }

    public List<ApiClient.IntegrityHistoryResult> getHistory(String callerPK) throws IOException {
        return apiClient.getIntegrityHistory(callerPK);
    }
}
