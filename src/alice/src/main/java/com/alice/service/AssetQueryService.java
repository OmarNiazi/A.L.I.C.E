package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class AssetQueryService {

    private final ApiClient apiClient;

    public AssetQueryService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.AssetStatusResult getAssetStatus(String assetId) throws IOException {
        return apiClient.getAssetStatus(assetId);
    }

    public List<ApiClient.AuditEntryResult> getAssetTrail(String assetId) throws IOException {
        return apiClient.getAssetTrail(assetId);
    }
}













