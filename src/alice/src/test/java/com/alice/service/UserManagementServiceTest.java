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
        String capturedCallerPK;
        String capturedTargetPK;
        String capturedRole;
        String capturedStatus;
        boolean simulateFailure = false;
        List<ManagedUserResult> stubUsers = List.of(new ManagedUserResult(
            "pk-admin", "omar", "Omar", "ADMIN", "ACTIVE", 1000L));

        @Override
        public List<ManagedUserResult> listUsers(String callerPK) throws IOException {
            capturedCallerPK = callerPK;
            if (simulateFailure) throw new IOException("List users failed (500): Server error");
            return stubUsers;
        }

        @Override
        public void updateUserRole(String callerPK, String targetPublicKey, String role)
                throws IOException {
            capturedCallerPK = callerPK;
            capturedTargetPK = targetPublicKey;
            capturedRole = role;
            if (simulateFailure) throw new IOException("Update user role failed (500): Server error");
        }

        @Override
        public void updateUserStatus(String callerPK, String targetPublicKey, String accountStatus)
                throws IOException {
            capturedCallerPK = callerPK;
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
        List<ApiClient.ManagedUserResult> users = service.listUsers("admin-pk");
        assertEquals(1, users.size());
        assertEquals("omar", users.get(0).username());
        assertEquals("ACTIVE", users.get(0).accountStatus());
    }

    @Test
    void listUsers_success_forwardsCallerPK() throws IOException {
        service.listUsers("admin-pk");
        assertEquals("admin-pk", mockApiClient.capturedCallerPK);
    }

    @Test
    void listUsers_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, () -> service.listUsers("admin-pk"));
    }

    @Test
    void updateUserRole_success_forwardsFields() throws IOException {
        service.updateUserRole("admin-pk", "target-pk", "COURIER");
        assertEquals("admin-pk", mockApiClient.capturedCallerPK);
        assertEquals("target-pk", mockApiClient.capturedTargetPK);
        assertEquals("COURIER", mockApiClient.capturedRole);
    }

    @Test
    void updateUserRole_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class,
            () -> service.updateUserRole("admin-pk", "target-pk", "SENDER"));
    }

    @Test
    void updateUserStatus_success_forwardsFields() throws IOException {
        service.updateUserStatus("admin-pk", "target-pk", "SUSPENDED");
        assertEquals("admin-pk", mockApiClient.capturedCallerPK);
        assertEquals("target-pk", mockApiClient.capturedTargetPK);
        assertEquals("SUSPENDED", mockApiClient.capturedStatus);
    }

    @Test
    void updateUserStatus_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class,
            () -> service.updateUserStatus("admin-pk", "target-pk", "ACTIVE"));
    }
}
