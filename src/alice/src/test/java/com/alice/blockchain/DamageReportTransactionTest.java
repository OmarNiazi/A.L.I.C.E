package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DamageReportTransactionTest {

    private static final String ASSET_ID    = "asset-444";
    private static final String REPORTER_PK = "courierPK";
    private static final String DESCRIPTION = "Screen cracked during transit";
    private static final long   TIMESTAMP   = 4_000_000L;

    private DamageReportTransaction tx;

    @BeforeEach
    void setUp() {
        tx = new DamageReportTransaction(ASSET_ID, REPORTER_PK, true, DESCRIPTION, TIMESTAMP);
    }

    // -- Type -----------------------------------------------------------------

    @Test
    void getType_isDAMAGE_FLAG() {
        assertEquals("DAMAGE_FLAG", tx.getType());
    }

    // -- Accessors -------------------------------------------------------------

    @Test
    void getReporterPK_returnsConstructorValue() {
        assertEquals(REPORTER_PK, tx.getReporterPK());
    }

    @Test
    void isDamaged_returnsConstructorValue_true() {
        assertTrue(tx.isDamaged());
    }

    @Test
    void isDamaged_constructedWithFalse_returnsFalse() {
        DamageReportTransaction notDamaged = new DamageReportTransaction(ASSET_ID, REPORTER_PK, false, "No damage", TIMESTAMP);
        assertFalse(notDamaged.isDamaged());
    }

    @Test
    void getDamageDescription_returnsRawDescription() {
        assertEquals(DESCRIPTION, tx.getDamageDescription());
    }

    // -- formatPayload ---------------------------------------------------------

    @Test
    void formatPayload_startsWithDAMAGE_FLAG() {
        assertTrue(tx.formatPayload().startsWith("DAMAGE_FLAG|"));
    }

    @Test
    void formatPayload_containsAssetId() {
        assertTrue(tx.formatPayload().contains(ASSET_ID));
    }

    @Test
    void formatPayload_containsReporterPK() {
        assertTrue(tx.formatPayload().contains(REPORTER_PK));
    }

    @Test
    void formatPayload_containsIsDamagedFlag() {
        assertTrue(tx.formatPayload().contains("true"));
    }

    @Test
    void formatPayload_doesNotContainRawDescription() {
        // Description is hashed, just like metadata in InitiateTransaction
        assertFalse(tx.formatPayload().contains(DESCRIPTION));
    }

    @Test
    void formatPayload_containsDescriptionHash() {
        String descHash = CryptoUtil.sha256(DESCRIPTION);
        assertTrue(tx.formatPayload().contains(descHash));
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
    void formatPayload_damagedTrueVsFalse_areDifferent() {
        DamageReportTransaction notDamaged = new DamageReportTransaction(ASSET_ID, REPORTER_PK, false, DESCRIPTION, TIMESTAMP);
        assertNotEquals(tx.formatPayload(), notDamaged.formatPayload());
    }

    @Test
    void formatPayload_changesWhenDescriptionChanges() {
        DamageReportTransaction other = new DamageReportTransaction(ASSET_ID, REPORTER_PK, true, "Different damage", TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }
}














