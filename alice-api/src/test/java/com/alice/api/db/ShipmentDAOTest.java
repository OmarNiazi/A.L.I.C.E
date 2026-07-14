package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("unit")
class ShipmentDAOTest {

    @Test
    void validateParticipantRoles_activeSenderAndReceiver_areAllowed() {
        assertDoesNotThrow(() -> ShipmentDAO.validateParticipantRoles(
            "sender", "SENDER", "ACTIVE", "receiver", "RECEIVER", "ACTIVE"));
    }

    @Test
    void validateParticipantRoles_activeAdminAndReceiver_areAllowed() {
        assertDoesNotThrow(() -> ShipmentDAO.validateParticipantRoles(
            "admin", "ADMIN", "ACTIVE", "receiver", "RECEIVER", "ACTIVE"));
    }

    @Test
    void validateParticipantRoles_activeAdminReceiver_isAllowed() {
        assertDoesNotThrow(() -> ShipmentDAO.validateParticipantRoles(
            "sender", "SENDER", "ACTIVE", "admin", "ADMIN", "ACTIVE"));
    }

    @Test
    void validateParticipantRoles_wrongSenderRole_isRejected() {
        assertThrows(SecurityException.class, () -> ShipmentDAO.validateParticipantRoles(
            "courier", "COURIER", "ACTIVE", "receiver", "RECEIVER", "ACTIVE"));
    }

    @Test
    void validateParticipantRoles_suspendedSender_isRejected() {
        assertThrows(SecurityException.class, () -> ShipmentDAO.validateParticipantRoles(
            "sender", "SENDER", "SUSPENDED", "receiver", "RECEIVER", "ACTIVE"));
    }

    @Test
    void validateParticipantRoles_wrongReceiverRole_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> ShipmentDAO.validateParticipantRoles(
            "sender", "SENDER", "ACTIVE", "courier", "COURIER", "ACTIVE"));
    }

    @Test
    void validateParticipantRoles_suspendedReceiver_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> ShipmentDAO.validateParticipantRoles(
            "sender", "SENDER", "ACTIVE", "receiver", "RECEIVER", "SUSPENDED"));
    }

    @Test
    void validateParticipantRoles_sameWallet_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> ShipmentDAO.validateParticipantRoles(
            "same", "SENDER", "ACTIVE", "same", "RECEIVER", "ACTIVE"));
    }
}
