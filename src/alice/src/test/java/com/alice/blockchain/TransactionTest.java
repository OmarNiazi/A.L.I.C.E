package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests shared abstract behaviour via InitiateTransaction as the concrete vehicle.
 * Subtype-specific payload rules are in their own test classes.
 */
public class TransactionTest {

    private static final String ASSET_ID    = "asset-uuid-001";
    private static final String SENDER_PK   = "senderpublickeyabc";
    private static final String RECEIVER_PK = "receiverpublickeyxyz";
    private static final String METADATA    = "{\"item\":\"parcel\"}";
    private static final long   TIMESTAMP   = 1_700_000_000_000L;

    private InitiateTransaction tx;

    @BeforeEach
    void setUp() {
        tx = new InitiateTransaction(ASSET_ID, SENDER_PK, RECEIVER_PK, METADATA, TIMESTAMP);
    }

    // -- Identity fields -------------------------------------------------------

    @Test
    void getTransactionId_isNonNullAndNonEmpty() {
        assertNotNull(tx.getTransactionId());
        assertFalse(tx.getTransactionId().isEmpty());
    }

    @Test
    void getTransactionId_matchesUuidFormat() {
        assertTrue(tx.getTransactionId().matches(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
        ));
    }

    @Test
    void twoDistinctTransactions_haveDistinctIds() {
        InitiateTransaction other = new InitiateTransaction(ASSET_ID, SENDER_PK, RECEIVER_PK, METADATA, TIMESTAMP);
        assertNotEquals(tx.getTransactionId(), other.getTransactionId());
    }

    @Test
    void getAssetId_returnsValuePassedToConstructor() {
        assertEquals(ASSET_ID, tx.getAssetId());
    }

    @Test
    void getTimestamp_returnsValuePassedToConstructor() {
        assertEquals(TIMESTAMP, tx.getTimestamp());
    }

    // -- Signature lifecycle ---------------------------------------------------

    @Test
    void getSignature_beforeSigning_isNull() {
        assertNull(tx.getSignature());
    }

    @Test
    void setSignature_thenGetSignature_returnsSameValue() {
        tx.setSignature("deadbeef");
        assertEquals("deadbeef", tx.getSignature());
    }

    // -- computeHash -----------------------------------------------------------

    @Test
    void computeHash_output_is64HexChars() {
        String hash = tx.computeHash();
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]{64}"));
    }

    @Test
    void computeHash_withoutSignature_isDeterministic() {
        assertEquals(tx.computeHash(), tx.computeHash());
    }

    @Test
    void computeHash_changesAfterSignatureIsSet() {
        String hashBefore = tx.computeHash();
        tx.setSignature("somesignaturehex");
        String hashAfter = tx.computeHash();
        assertNotEquals(hashBefore, hashAfter);
    }

    @Test
    void computeHash_withSignature_isDeterministicForSameSignature() {
        tx.setSignature("fixedsignature");
        assertEquals(tx.computeHash(), tx.computeHash());
    }
}














