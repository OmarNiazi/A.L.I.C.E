package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("unit")
class DeliveryDAOTest {

    @Test
    void validateDeliveryStatus_intactInTransit_requiresDelivered() {
        assertDoesNotThrow(() ->
            DeliveryDAO.validateDeliveryStatus("IN_TRANSIT", false, "DELIVERED"));
    }

    @Test
    void validateDeliveryStatus_damagedAsset_requiresDeliveredDamaged() {
        assertDoesNotThrow(() ->
            DeliveryDAO.validateDeliveryStatus("DAMAGED", true, "DELIVERED_DAMAGED"));
    }

    @Test
    void validateDeliveryStatus_cannotInventDamage() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () ->
            DeliveryDAO.validateDeliveryStatus("IN_TRANSIT", false, "DELIVERED_DAMAGED"));

        assertTrue(error.getMessage().contains("DELIVERED"));
    }

    @Test
    void validateDeliveryStatus_cannotDropRecordedDamage() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () ->
            DeliveryDAO.validateDeliveryStatus("DAMAGED", true, "DELIVERED"));

        assertTrue(error.getMessage().contains("DELIVERED_DAMAGED"));
    }

    @Test
    void validateDeliveryStatus_terminalState_isRejected() {
        assertThrows(IllegalStateException.class, () ->
            DeliveryDAO.validateDeliveryStatus("DELIVERED", false, "DELIVERED"));
    }

    @Test
    void validateReceiver_intendedReceiver_isAllowed() {
        assertDoesNotThrow(() -> DeliveryDAO.validateReceiver("receiver-pk", "receiver-pk"));
    }

    @Test
    void validateReceiver_unrelatedParty_isForbidden() {
        assertThrows(SecurityException.class, () ->
            DeliveryDAO.validateReceiver("receiver-pk", "other-pk"));
    }

    @Test
    void validateActiveActor_activeAccount_isAllowed() {
        assertDoesNotThrow(() -> DeliveryDAO.validateActiveActor("ACTIVE"));
    }

    @Test
    void validateActiveActor_suspendedOrUnknownAccount_isForbidden() {
        assertThrows(SecurityException.class,
            () -> DeliveryDAO.validateActiveActor("SUSPENDED"));
        assertThrows(SecurityException.class,
            () -> DeliveryDAO.validateActiveActor(null));
    }
}
