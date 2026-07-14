package com.alice.service;

import com.alice.api.ApiClient;

import java.io.IOException;
import java.util.List;

public class UserManagementService {

    private final ApiClient apiClient;

    public UserManagementService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public List<ApiClient.ManagedUserResult> listUsers() throws IOException {
        return apiClient.listUsers();
    }

    public void updateUserRole(String targetPublicKey, String role) throws IOException {
        apiClient.updateUserRole(targetPublicKey, role);
    }

    public void updateUserStatus(String targetPublicKey, String accountStatus)
            throws IOException {
        apiClient.updateUserStatus(targetPublicKey, accountStatus);
    }
}
