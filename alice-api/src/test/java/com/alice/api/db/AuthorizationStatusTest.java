package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("unit")
class AuthorizationStatusTest {

    @Test
    void activeAdmin_isAcceptedByEveryAdminPolicy() {
        assertDoesNotThrow(() -> UserManagementDAO.validateAdminCaller("ADMIN", "ACTIVE"));
        assertDoesNotThrow(() -> IntegrityDAO.validateAdminCaller("ADMIN", "ACTIVE"));
        assertDoesNotThrow(() -> AdminDashboardDAO.validateAdminCaller("ADMIN", "ACTIVE"));
    }

    @Test
    void suspendedAdmin_isRejectedByEveryAdminPolicy() {
        assertThrows(SecurityException.class,
            () -> UserManagementDAO.validateAdminCaller("ADMIN", "SUSPENDED"));
        assertThrows(SecurityException.class,
            () -> IntegrityDAO.validateAdminCaller("ADMIN", "SUSPENDED"));
        assertThrows(SecurityException.class,
            () -> AdminDashboardDAO.validateAdminCaller("ADMIN", "SUSPENDED"));
    }

    @Test
    void directory_requiresActiveRecognisedCaller() {
        assertDoesNotThrow(() -> UserManagementDAO.validateDirectoryCaller("ACTIVE"));
        assertThrows(SecurityException.class,
            () -> UserManagementDAO.validateDirectoryCaller("SUSPENDED"));
        assertThrows(SecurityException.class,
            () -> UserManagementDAO.validateDirectoryCaller(null));
    }

    @Test
    void assetQueries_requireActiveRecognisedCaller() {
        assertDoesNotThrow(() -> AssetQueryDAO.validateActiveCaller("SENDER", "ACTIVE"));
        assertThrows(SecurityException.class,
            () -> AssetQueryDAO.validateActiveCaller("ADMIN", "SUSPENDED"));
        assertThrows(SecurityException.class,
            () -> AssetQueryDAO.validateActiveCaller(null, null));
    }

    @Test
    void adminCannotDemoteOrSuspendItself() {
        assertThrows(SecurityException.class,
            () -> UserManagementDAO.validateDifferentTarget("admin-pk", "admin-pk"));
        assertDoesNotThrow(() ->
            UserManagementDAO.validateDifferentTarget("admin-pk", "other-pk"));
    }
}
