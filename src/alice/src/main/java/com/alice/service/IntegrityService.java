package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;

public class IntegrityService {

    private final ApiClient apiClient;

    public IntegrityService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.IntegrityCheckResult runIntegrityCheck(String callerPK) throws IOException {
        return apiClient.runIntegrityCheck(callerPK);
    }
}
