package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class BlockTest {

    private static final String PREV_HASH = "a".repeat(64);
    private static final long   TIMESTAMP = 1_000_000L;

    private InitiateTransaction sampleTx;

    @BeforeEach
    void setUp() {
        sampleTx = new InitiateTransaction("asset-1", "senderPK", "receiverPK", "{}", TIMESTAMP);
        sampleTx.setSignature("fakesig");
    }

    // -- Genesis block ---------------------------------------------------------

    @Test
    void genesis_hasHeight0() {
        assertEquals(0, Block.genesis().getHeight());
    }

    @Test
    void genesis_previousHashIsAllZeros() {
        assertEquals("0".repeat(64), Block.genesis().getPreviousHash());
    }

    @Test
    void genesis_currentHashIsNullBeforeFinalise() {
        assertNull(Block.genesis().getCurrentHash());
    }

    @Test
    void genesis_afterFinalise_currentHashIsNonNull() {
        Block g = Block.genesis();
        g.finalise();
        assertNotNull(g.getCurrentHash());
    }

    @Test
    void genesis_afterFinalise_currentHashIs64HexChars() {
        Block g = Block.genesis();
        g.finalise();
        assertEquals(64, g.getCurrentHash().length());
        assertTrue(g.getCurrentHash().matches("[0-9a-f]{64}"));
    }

    // -- computeHash determinism & sensitivity ---------------------------------

    @Test
    void computeHash_sameBlock_returnsSameValueEachTime() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        assertEquals(b.computeHash(), b.computeHash());
    }

    @Test
    void computeHash_changesWhenHeightChanges() {
        Block b1 = new Block(1, PREV_HASH, TIMESTAMP);
        Block b2 = new Block(2, PREV_HASH, TIMESTAMP);
        assertNotEquals(b1.computeHash(), b2.computeHash());
    }

    @Test
    void computeHash_changesWhenPreviousHashChanges() {
        Block b1 = new Block(1, "a".repeat(64), TIMESTAMP);
        Block b2 = new Block(1, "b".repeat(64), TIMESTAMP);
        assertNotEquals(b1.computeHash(), b2.computeHash());
    }

    @Test
    void computeHash_changesWhenTimestampChanges() {
        Block b1 = new Block(1, PREV_HASH, TIMESTAMP);
        Block b2 = new Block(1, PREV_HASH, TIMESTAMP + 1);
        assertNotEquals(b1.computeHash(), b2.computeHash());
    }

    @Test
    void computeHash_changesAfterTransactionIsAdded() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        String hashBefore = b.computeHash();
        b.addTransaction(sampleTx);
        assertNotEquals(hashBefore, b.computeHash());
    }

    // -- finalise --------------------------------------------------------------

    @Test
    void finalise_locksCurrentHashToComputedHash() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        b.addTransaction(sampleTx);
        b.finalise();
        assertEquals(b.computeHash(), b.getCurrentHash());
    }

    @Test
    void getCurrentHash_beforeFinalise_isNull() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        assertNull(b.getCurrentHash());
    }

    // -- Merkle root -----------------------------------------------------------

    @Test
    void computeMerkleRoot_emptyBlock_isHashOfEmptyString() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        assertEquals(CryptoUtil.sha256(""), b.computeMerkleRoot());
    }

    @Test
    void computeMerkleRoot_withOneTransaction_isDeterministic() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        b.addTransaction(sampleTx);
        assertEquals(b.computeMerkleRoot(), b.computeMerkleRoot());
    }

    @Test
    void computeMerkleRoot_changesWhenTransactionSignatureChanges() {
        Block b1 = new Block(1, PREV_HASH, TIMESTAMP);
        InitiateTransaction tx1 = new InitiateTransaction("asset-1", "sPK", "rPK", "{}", TIMESTAMP);
        tx1.setSignature("sig-a");
        b1.addTransaction(tx1);

        Block b2 = new Block(1, PREV_HASH, TIMESTAMP);
        InitiateTransaction tx2 = new InitiateTransaction("asset-1", "sPK", "rPK", "{}", TIMESTAMP);
        tx2.setSignature("sig-b");
        b2.addTransaction(tx2);

        assertNotEquals(b1.computeMerkleRoot(), b2.computeMerkleRoot());
    }

    @Test
    void computeMerkleRoot_twoTransactionsVsOne_differs() {
        CustodyTransferTransaction tx2 = new CustodyTransferTransaction("asset-1", "sPK", "cPK", TIMESTAMP);
        tx2.setSignature("sig2");

        Block b1 = new Block(1, PREV_HASH, TIMESTAMP);
        b1.addTransaction(sampleTx);

        Block b2 = new Block(1, PREV_HASH, TIMESTAMP);
        b2.addTransaction(sampleTx);
        b2.addTransaction(tx2);

        assertNotEquals(b1.computeMerkleRoot(), b2.computeMerkleRoot());
    }

    // -- Accessors -------------------------------------------------------------

    @Test
    void getTransactions_returnsAllAddedTransactions() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        b.addTransaction(sampleTx);
        assertEquals(1, b.getTransactions().size());
        assertSame(sampleTx, b.getTransactions().get(0));
    }

    @Test
    void getTransactions_returnsUnmodifiableList() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        b.addTransaction(sampleTx);
        List<Transaction> txs = b.getTransactions();
        assertThrows(UnsupportedOperationException.class, () -> txs.add(sampleTx));
    }

    @Test
    void getTransactionCount_matchesNumberOfAddedTransactions() {
        Block b = new Block(1, PREV_HASH, TIMESTAMP);
        assertEquals(0, b.getTransactionCount());
        b.addTransaction(sampleTx);
        assertEquals(1, b.getTransactionCount());
    }
}














