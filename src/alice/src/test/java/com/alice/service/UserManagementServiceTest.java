package com.alice.service;

import com.alice.api.ApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class UserManagementServiceTest {

    private UserManagementService service;
    private CapturingApiClient mockApiClient;

    private static class CapturingApiClient extends ApiClient {
        String capturedTargetPK;
        String capturedRole;
        String capturedStatus;
        boolean simulateFailure = false;
        List<ManagedUserResult> stubUsers = List.of(new ManagedUserResult(
            "pk-admin", "omar", "Omar", "ADMIN", "ACTIVE", 1000L));

        @Override
        public List<ManagedUserResult> listUsers() throws IOException {
            if (simulateFailure) throw new IOException("List users failed (500): Server error");
            return stubUsers;
        }

        @Override
        public void updateUserRole(String targetPublicKey, String role)
                throws IOException {
            capturedTargetPK = targetPublicKey;
            capturedRole = role;
            if (simulateFailure) throw new IOException("Update user role failed (500): Server error");
        }

        @Override
        public void updateUserStatus(String targetPublicKey, String accountStatus)
                throws IOException {
            capturedTargetPK = targetPublicKey;
            capturedStatus = accountStatus;
            if (simulateFailure) throw new IOException("Update user status failed (500): Server error");
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        service = new UserManagementService(mockApiClient);
    }

    @Test
    void listUsers_success_returnsUsers() throws IOException {
        List<ApiClient.ManagedUserResult> users = service.listUsers();
        assertEquals(1, users.size());
        assertEquals("omar", users.get(0).username());
        assertEquals("ACTIVE", users.get(0).accountStatus());
    }

    @Test
    void listUsers_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, service::listUsers);
    }

    @Test
    void updateUserRole_success_forwardsFields() throws IOException {
        service.updateUserRole("target-pk", "COURIER");
        assertEquals("target-pk", mockApiClient.capturedTargetPK);
        assertEquals("COURIER", mockApiClient.capturedRole);
    }

    @Test
    void updateUserRole_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class,
            () -> service.updateUserRole("target-pk", "SENDER"));
    }

    @Test
    void updateUserStatus_success_forwardsFields() throws IOException {
        service.updateUserStatus("target-pk", "SUSPENDED");
        assertEquals("target-pk", mockApiClient.capturedTargetPK);
        assertEquals("SUSPENDED", mockApiClient.capturedStatus);
    }

    @Test
    void updateUserStatus_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class,
            () -> service.updateUserStatus("target-pk", "ACTIVE"));
    }
}
