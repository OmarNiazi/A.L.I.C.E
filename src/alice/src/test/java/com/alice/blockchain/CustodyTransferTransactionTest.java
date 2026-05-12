package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CustodyTransferTransactionTest {

    private static final String ASSET_ID  = "asset-222";
    private static final String FROM_PK   = "senderPK";
    private static final String TO_PK     = "courierPK";
    private static final long   TIMESTAMP = 2_000_000L;

    private CustodyTransferTransaction tx;

    @BeforeEach
    void setUp() {
        tx = new CustodyTransferTransaction(ASSET_ID, FROM_PK, TO_PK, TIMESTAMP);
    }

    // -- Type -----------------------------------------------------------------

    @Test
    void getType_isCUSTODY_TRANSFER() {
        assertEquals("CUSTODY_TRANSFER", tx.getType());
    }

    // -- Accessors -------------------------------------------------------------

    @Test
    void getFromPK_returnsConstructorValue() {
        assertEquals(FROM_PK, tx.getFromPK());
    }

    @Test
    void getToPK_returnsConstructorValue() {
        assertEquals(TO_PK, tx.getToPK());
    }

    // -- formatPayload ---------------------------------------------------------

    @Test
    void formatPayload_startsWithCUSTODY_TRANSFER() {
        assertTrue(tx.formatPayload().startsWith("CUSTODY_TRANSFER|"));
    }

    @Test
    void formatPayload_containsAssetId() {
        assertTrue(tx.formatPayload().contains(ASSET_ID));
    }

    @Test
    void formatPayload_containsFromPK() {
        assertTrue(tx.formatPayload().contains(FROM_PK));
    }

    @Test
    void formatPayload_containsToPK() {
        assertTrue(tx.formatPayload().contains(TO_PK));
    }

    @Test
    void formatPayload_containsTimestamp() {
        assertTrue(tx.formatPayload().contains(String.valueOf(TIMESTAMP)));
    }

    @Test
    void formatPayload_isDeterministic() {
        assertEquals(tx.formatPayload(), tx.formatPayload());
    }

    @Test
    void formatPayload_changesWhenFromPKChanges() {
        CustodyTransferTransaction other = new CustodyTransferTransaction(ASSET_ID, "differentFrom", TO_PK, TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }

    @Test
    void formatPayload_changesWhenToPKChanges() {
        CustodyTransferTransaction other = new CustodyTransferTransaction(ASSET_ID, FROM_PK, "differentTo", TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }

    @Test
    void formatPayload_swappedFromAndTo_producesDifferentPayload() {
        // Transfer A->B must not equal transfer B->A
        CustodyTransferTransaction swapped = new CustodyTransferTransaction(ASSET_ID, TO_PK, FROM_PK, TIMESTAMP);
        assertNotEquals(tx.formatPayload(), swapped.formatPayload());
    }
}














