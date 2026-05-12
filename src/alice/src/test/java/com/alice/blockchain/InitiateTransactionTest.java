package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class InitiateTransactionTest {

    private static final String ASSET_ID    = "asset-111";
    private static final String SENDER_PK   = "senderPK";
    private static final String RECEIVER_PK = "receiverPK";
    private static final String METADATA    = "{\"item\":\"laptop\"}";
    private static final long   TIMESTAMP   = 1_000_000L;

    private InitiateTransaction tx;

    @BeforeEach
    void setUp() {
        tx = new InitiateTransaction(ASSET_ID, SENDER_PK, RECEIVER_PK, METADATA, TIMESTAMP);
    }

    // -- Type -----------------------------------------------------------------

    @Test
    void getType_isGENESIS() {
        assertEquals("GENESIS", tx.getType());
    }

    // -- Accessors -------------------------------------------------------------

    @Test
    void getSenderPK_returnsConstructorValue() {
        assertEquals(SENDER_PK, tx.getSenderPK());
    }

    @Test
    void getReceiverPK_returnsConstructorValue() {
        assertEquals(RECEIVER_PK, tx.getReceiverPK());
    }

    @Test
    void getMetadataJson_returnsRawMetadata() {
        assertEquals(METADATA, tx.getMetadataJson());
    }

    // -- formatPayload ---------------------------------------------------------

    @Test
    void formatPayload_startsWithGENESIS() {
        assertTrue(tx.formatPayload().startsWith("GENESIS|"));
    }

    @Test
    void formatPayload_containsAssetId() {
        assertTrue(tx.formatPayload().contains(ASSET_ID));
    }

    @Test
    void formatPayload_containsSenderPK() {
        assertTrue(tx.formatPayload().contains(SENDER_PK));
    }

    @Test
    void formatPayload_containsReceiverPK() {
        assertTrue(tx.formatPayload().contains(RECEIVER_PK));
    }

    @Test
    void formatPayload_doesNotContainRawMetadata() {
        // Metadata is hashed before inclusion - raw JSON must not appear in payload
        assertFalse(tx.formatPayload().contains(METADATA));
    }

    @Test
    void formatPayload_containsMetadataHash() {
        String metadataHash = CryptoUtil.sha256(METADATA);
        assertTrue(tx.formatPayload().contains(metadataHash));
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
    void formatPayload_changesWhenAssetIdChanges() {
        InitiateTransaction other = new InitiateTransaction("different-asset", SENDER_PK, RECEIVER_PK, METADATA, TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }

    @Test
    void formatPayload_changesWhenSenderChanges() {
        InitiateTransaction other = new InitiateTransaction(ASSET_ID, "otherSender", RECEIVER_PK, METADATA, TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }

    @Test
    void formatPayload_changesWhenReceiverChanges() {
        InitiateTransaction other = new InitiateTransaction(ASSET_ID, SENDER_PK, "otherReceiver", METADATA, TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }

    @Test
    void formatPayload_changesWhenMetadataChanges() {
        InitiateTransaction other = new InitiateTransaction(ASSET_ID, SENDER_PK, RECEIVER_PK, "{\"item\":\"phone\"}", TIMESTAMP);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }

    @Test
    void formatPayload_changesWhenTimestampChanges() {
        InitiateTransaction other = new InitiateTransaction(ASSET_ID, SENDER_PK, RECEIVER_PK, METADATA, TIMESTAMP + 1);
        assertNotEquals(tx.formatPayload(), other.formatPayload());
    }
}














