package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("unit")
class CustodyTransferDAOTest {

    @Test
    void validateTransferParties_differentWallets_areAllowed() {
        assertDoesNotThrow(() ->
            CustodyDAO.validateTransferParties("sender-pk", "courier-pk"));
    }

    @Test
    void validateTransferParties_sameWallet_isRejected() {
        assertThrows(IllegalStateException.class, () ->
            CustodyDAO.validateTransferParties("courier-pk", "courier-pk"));
    }

    @Test
    void validateTransferParties_missingWallet_isRejected() {
        assertThrows(IllegalArgumentException.class, () ->
            CustodyDAO.validateTransferParties("", "courier-pk"));
    }
}
