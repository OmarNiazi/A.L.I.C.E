package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class UserManagementService {

    private final ApiClient apiClient;

    public UserManagementService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public List<ApiClient.ManagedUserResult> listUsers(String callerPK) throws IOException {
        return apiClient.listUsers(callerPK);
    }

    public void updateUserRole(String callerPK, String targetPublicKey, String role)
            throws IOException {
        apiClient.updateUserRole(callerPK, targetPublicKey, role);
    }

    public void updateUserStatus(String callerPK, String targetPublicKey, String accountStatus)
            throws IOException {
        apiClient.updateUserStatus(callerPK, targetPublicKey, accountStatus);
    }
}
