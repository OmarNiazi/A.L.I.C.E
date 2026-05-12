package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class AssetQueryService {

    private final ApiClient apiClient;

    public AssetQueryService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.AssetStatusResult getAssetStatus(String assetId, String callerPK) throws IOException {
        return apiClient.getAssetStatus(assetId, callerPK);
    }

    public List<ApiClient.AuditEntryResult> getAssetTrail(String assetId, String callerPK) throws IOException {
        return apiClient.getAssetTrail(assetId, callerPK);
    }
}














