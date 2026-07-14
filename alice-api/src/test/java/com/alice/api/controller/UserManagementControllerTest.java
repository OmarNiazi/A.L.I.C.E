package com.alice.api.controller;

import com.alice.api.db.UserManagementDAO;
import com.alice.api.dto.ManagedUserResponse;
import com.alice.api.dto.UpdateUserRoleRequest;
import com.alice.api.dto.UpdateUserStatusRequest;
import com.alice.api.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class UserManagementControllerTest {

    private UserManagementDAO mockDao;
    private UserManagementController controller;
    private boolean simulateSqlException;
    private boolean simulateForbidden;
    private boolean simulateMissingUser;
    private List<ManagedUserResponse> stubUsers;
    private String capturedCallerPK;
    private String capturedTargetPK;
    private User.Role capturedRole;
    private User.AccountStatus capturedStatus;

    @BeforeEach
    void setUp() {
        simulateSqlException = false;
        simulateForbidden = false;
        simulateMissingUser = false;
        stubUsers = List.of(new ManagedUserResponse(
            "pk-admin", "omar", "Omar", "ADMIN", "ACTIVE", 1000L));
        capturedCallerPK = null;
        capturedTargetPK = null;
        capturedRole = null;
        capturedStatus = null;

        mockDao = new UserManagementDAO(null) {
            @Override
            public List<ManagedUserResponse> listUsers(String callerPK) throws SQLException {
                capturedCallerPK = callerPK;
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                if (simulateForbidden) throw new SecurityException("ADMIN role required");
                return stubUsers;
            }

            @Override
            public boolean updateRole(String callerPK, String targetPublicKey, User.Role role)
                    throws SQLException {
                capturedCallerPK = callerPK;
                capturedTargetPK = targetPublicKey;
                capturedRole = role;
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                if (simulateForbidden) throw new SecurityException("ADMIN role required");
                return !simulateMissingUser;
            }

            @Override
            public boolean updateStatus(String callerPK, String targetPublicKey,
                                        User.AccountStatus accountStatus) throws SQLException {
                capturedCallerPK = callerPK;
                capturedTargetPK = targetPublicKey;
                capturedStatus = accountStatus;
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                if (simulateForbidden) throw new SecurityException("ADMIN role required");
                return !simulateMissingUser;
            }
        };
        controller = new UserManagementController(mockDao);
    }

    @Test
    void listUsers_admin_returns200WithUsers() {
        ResponseEntity<?> res = controller.listUsers(principal("admin-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertSame(stubUsers, res.getBody());
    }

    @Test
    void listUsers_admin_forwardsCallerPK() {
        controller.listUsers(principal("admin-pk"));
        assertEquals("admin-pk", capturedCallerPK);
    }

    @Test
    void listUsers_nonAdmin_returns403WithMessage() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.listUsers(principal("sender-pk"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("ADMIN"));
    }

    @Test
    void listUsers_sqlException_returns500WithDetails() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.listUsers(principal("admin-pk"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void updateRole_valid_returns200AndForwardsFields() {
        ResponseEntity<?> res = controller.updateRole(
            principal("admin-pk"), new UpdateUserRoleRequest("target-pk", "COURIER"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals("admin-pk", capturedCallerPK);
        assertEquals("target-pk", capturedTargetPK);
        assertEquals(User.Role.COURIER, capturedRole);
    }

    @Test
    void updateRole_invalidRole_returns400() {
        ResponseEntity<?> res = controller.updateRole(
            principal("admin-pk"), new UpdateUserRoleRequest("target-pk", "DRIVER"));
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Invalid role"));
    }

    @Test
    void updateRole_missingUser_returns404() {
        simulateMissingUser = true;
        ResponseEntity<?> res = controller.updateRole(
            principal("admin-pk"), new UpdateUserRoleRequest("missing-pk", "SENDER"));
        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    }

    @Test
    void updateStatus_valid_returns200AndForwardsFields() {
        ResponseEntity<?> res = controller.updateStatus(
            principal("admin-pk"), new UpdateUserStatusRequest("target-pk", "SUSPENDED"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals("admin-pk", capturedCallerPK);
        assertEquals("target-pk", capturedTargetPK);
        assertEquals(User.AccountStatus.SUSPENDED, capturedStatus);
    }

    @Test
    void updateStatus_invalidStatus_returns400() {
        ResponseEntity<?> res = controller.updateStatus(
            principal("admin-pk"), new UpdateUserStatusRequest("target-pk", "DISABLED"));
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Invalid account status"));
    }

    @Test
    void updateStatus_nonAdmin_returns403() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.updateStatus(
            principal("sender-pk"), new UpdateUserStatusRequest("target-pk", "ACTIVE"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }
}
