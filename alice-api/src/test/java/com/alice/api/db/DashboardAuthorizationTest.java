package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("unit")
class DashboardAuthorizationTest {

    @Test
    void senderDashboard_activeSenderAndAdmin_areAllowed() {
        assertDoesNotThrow(() ->
            SenderDashboardDAO.validateDashboardCaller("SENDER", "ACTIVE"));
        assertDoesNotThrow(() ->
            SenderDashboardDAO.validateDashboardCaller("ADMIN", "ACTIVE"));
    }

    @Test
    void senderDashboard_wrongRoleSuspendedAndUnknown_areDenied() {
        assertThrows(SecurityException.class, () ->
            SenderDashboardDAO.validateDashboardCaller("COURIER", "ACTIVE"));
        assertThrows(SecurityException.class, () ->
            SenderDashboardDAO.validateDashboardCaller("SENDER", "SUSPENDED"));
        assertThrows(SecurityException.class, () ->
            SenderDashboardDAO.validateDashboardCaller(null, null));
    }

    @Test
    void courierDashboard_activeCourierAndAdmin_areAllowed() {
        assertDoesNotThrow(() ->
            CourierDashboardDAO.validateDashboardCaller("COURIER", "ACTIVE"));
        assertDoesNotThrow(() ->
            CourierDashboardDAO.validateDashboardCaller("ADMIN", "ACTIVE"));
    }

    @Test
    void courierDashboard_wrongRoleSuspendedAndUnknown_areDenied() {
        assertThrows(SecurityException.class, () ->
            CourierDashboardDAO.validateDashboardCaller("RECEIVER", "ACTIVE"));
        assertThrows(SecurityException.class, () ->
            CourierDashboardDAO.validateDashboardCaller("COURIER", "SUSPENDED"));
        assertThrows(SecurityException.class, () ->
            CourierDashboardDAO.validateDashboardCaller(null, null));
    }

    @Test
    void receiverDashboard_activeReceiverAndAdmin_areAllowed() {
        assertDoesNotThrow(() ->
            ReceiverDashboardDAO.validateDashboardCaller("RECEIVER", "ACTIVE"));
        assertDoesNotThrow(() ->
            ReceiverDashboardDAO.validateDashboardCaller("ADMIN", "ACTIVE"));
    }

    @Test
    void receiverDashboard_wrongRoleSuspendedAndUnknown_areDenied() {
        assertThrows(SecurityException.class, () ->
            ReceiverDashboardDAO.validateDashboardCaller("SENDER", "ACTIVE"));
        assertThrows(SecurityException.class, () ->
            ReceiverDashboardDAO.validateDashboardCaller("RECEIVER", "SUSPENDED"));
        assertThrows(SecurityException.class, () ->
            ReceiverDashboardDAO.validateDashboardCaller(null, null));
    }
}
