package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DeliveryTransactionTest {

    private static final String ASSET_ID  = "asset-333";
    private static final String RECV_PK   = "receiverPK";
    private static final long   TIMESTAMP = 3_000_000L;

    private DeliveryTransaction deliveredTx;
    private DeliveryTransaction deliveredDamagedTx;

    @BeforeEach
    void setUp() {
        deliveredTx        = new DeliveryTransaction(ASSET_ID, RECV_PK, "DELIVERED",         TIMESTAMP);
        deliveredDamagedTx = new DeliveryTransaction(ASSET_ID, RECV_PK, "DELIVERED_DAMAGED", TIMESTAMP);
    }

    // -- Type -----------------------------------------------------------------

    @Test
    void getType_isDELIVERY() {
        assertEquals("DELIVERY", deliveredTx.getType());
    }

    // -- Accessors -------------------------------------------------------------

    @Test
    void getReceiverPK_returnsConstructorValue() {
        assertEquals(RECV_PK, deliveredTx.getReceiverPK());
    }

    @Test
    void getDeliveryStatus_delivered_returnsCorrectValue() {
        assertEquals("DELIVERED", deliveredTx.getDeliveryStatus());
    }

    @Test
    void getDeliveryStatus_deliveredDamaged_returnsCorrectValue() {
        assertEquals("DELIVERED_DAMAGED", deliveredDamagedTx.getDeliveryStatus());
    }

    // -- formatPayload ---------------------------------------------------------

    @Test
    void formatPayload_startsWithDELIVERY() {
        assertTrue(deliveredTx.formatPayload().startsWith("DELIVERY|"));
    }

    @Test
    void formatPayload_containsAssetId() {
        assertTrue(deliveredTx.formatPayload().contains(ASSET_ID));
    }

    @Test
    void formatPayload_containsReceiverPK() {
        assertTrue(deliveredTx.formatPayload().contains(RECV_PK));
    }

    @Test
    void formatPayload_containsDeliveryStatus() {
        assertTrue(deliveredTx.formatPayload().contains("DELIVERED"));
    }

    @Test
    void formatPayload_containsTimestamp() {
        assertTrue(deliveredTx.formatPayload().contains(String.valueOf(TIMESTAMP)));
    }

    @Test
    void formatPayload_isDeterministic() {
        assertEquals(deliveredTx.formatPayload(), deliveredTx.formatPayload());
    }

    @Test
    void formatPayload_deliveredVsDeliveredDamaged_areDifferent() {
        assertNotEquals(deliveredTx.formatPayload(), deliveredDamagedTx.formatPayload());
    }
}














