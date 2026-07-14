package com.alice.api.controller;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("unit")
class DashboardControllerAuthorizationTest {

    @Test
    void legacyAdminRoutes_requireActiveAdmin() {
        assertTrue(DashboardController.isActiveAdmin("ADMIN", "ACTIVE"));
        assertFalse(DashboardController.isActiveAdmin("ADMIN", "SUSPENDED"));
        assertFalse(DashboardController.isActiveAdmin("SENDER", "ACTIVE"));
        assertFalse(DashboardController.isActiveAdmin(null, null));
    }
}
