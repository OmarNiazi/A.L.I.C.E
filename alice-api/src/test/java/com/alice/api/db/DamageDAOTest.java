package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("unit")
class DamageDAOTest {

    @Test
    void validateReporter_inTransitCurrentHolder_isAllowed() {
        assertDoesNotThrow(() ->
            DamageDAO.validateReporter("IN_TRANSIT", "courier-pk", "receiver-pk", "courier-pk"));
    }

    @Test
    void validateReporter_inTransitIntendedReceiver_isAllowed() {
        assertDoesNotThrow(() ->
            DamageDAO.validateReporter("IN_TRANSIT", "courier-pk", "receiver-pk", "receiver-pk"));
    }

    @Test
    void validateReporter_inTransitUnrelatedParty_isRejected() {
        SecurityException error = assertThrows(SecurityException.class, () ->
            DamageDAO.validateReporter("IN_TRANSIT", "courier-pk", "receiver-pk", "other-pk"));

        assertTrue(error.getMessage().contains("intended receiver"));
    }

    @Test
    void validateReporter_deliveredCurrentHolder_isAllowed() {
        assertDoesNotThrow(() ->
            DamageDAO.validateReporter("DELIVERED", "receiver-pk", "receiver-pk", "receiver-pk"));
    }

    @Test
    void validateReporter_deliveredNonHolder_isRejected() {
        assertThrows(SecurityException.class, () ->
            DamageDAO.validateReporter("DELIVERED", "holder-pk", "receiver-pk", "receiver-pk"));
    }

    @Test
    void validateReporter_ineligibleState_isRejected() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () ->
            DamageDAO.validateReporter("CREATED", "sender-pk", "receiver-pk", "receiver-pk"));

        assertTrue(error.getMessage().contains("CREATED"));
    }

    @Test
    void validateActiveActor_activeAccount_isAllowed() {
        assertDoesNotThrow(() -> DamageDAO.validateActiveActor("ACTIVE"));
    }

    @Test
    void validateActiveActor_suspendedOrUnknownAccount_isForbidden() {
        assertThrows(SecurityException.class,
            () -> DamageDAO.validateActiveActor("SUSPENDED"));
        assertThrows(SecurityException.class,
            () -> DamageDAO.validateActiveActor(null));
    }
}
