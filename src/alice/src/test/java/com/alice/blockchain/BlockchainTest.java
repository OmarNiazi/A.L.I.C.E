package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class BlockchainTest {

    private static final String ASSET_A = "asset-aaa";
    private static final String ASSET_B = "asset-bbb";

    private Blockchain chain;

    @BeforeEach
    void setUp() {
        chain = new Blockchain();
    }

    // Helper: build a signed InitiateTransaction for a given asset
    private InitiateTransaction initTx(String assetId) {
        InitiateTransaction tx = new InitiateTransaction(assetId, "senderPK", "receiverPK", "{}", System.currentTimeMillis());
        tx.setSignature("stub-sig");
        return tx;
    }

    // -- Initial state ---------------------------------------------------------

    @Test
    void newBlockchain_containsExactlyOneBlock() {
        assertEquals(1, chain.size());
    }

    @Test
    void newBlockchain_block0IsGenesis_previousHashAllZeros() {
        assertEquals("0".repeat(64), chain.getChain().get(0).getPreviousHash());
    }

    @Test
    void newBlockchain_block0_hasNonNullHash() {
        assertNotNull(chain.getChain().get(0).getCurrentHash());
    }

    @Test
    void newBlockchain_isChainValid_returnsTrue() {
        assertTrue(chain.isChainValid());
    }

    // -- createBlock -----------------------------------------------------------

    @Test
    void createBlock_increasesChainSizeByOne() {
        chain.createBlock(initTx(ASSET_A));
        assertEquals(2, chain.size());
    }

    @Test
    void createBlock_newBlockLinksToLatestBlock() {
        Block first = chain.createBlock(initTx(ASSET_A));
        assertEquals(chain.getChain().get(0).getCurrentHash(), first.getPreviousHash());
    }

    @Test
    void createBlock_newBlockHeightIsChainSizeMinusOne() {
        Block block = chain.createBlock(initTx(ASSET_A));
        assertEquals(1, block.getHeight());
    }

    @Test
    void createBlock_multipleBlocks_allLinksAreCorrect() {
        chain.createBlock(initTx(ASSET_A));
        chain.createBlock(initTx(ASSET_B));
        chain.createBlock(initTx("asset-ccc"));

        List<Block> blocks = chain.getChain();
        for (int i = 1; i < blocks.size(); i++) {
            assertEquals(blocks.get(i - 1).getCurrentHash(), blocks.get(i).getPreviousHash(),
                "Block " + i + " must link to block " + (i - 1));
        }
    }

    @Test
    void createBlock_chainRemainsValidAfterMultipleBlocks() {
        chain.createBlock(initTx(ASSET_A));
        chain.createBlock(initTx(ASSET_B));
        chain.createBlock(initTx("asset-ccc"));
        assertTrue(chain.isChainValid());
    }

    @Test
    void createBlock_returnsBlockWithTransactionAttached() {
        InitiateTransaction tx = initTx(ASSET_A);
        Block block = chain.createBlock(tx);
        assertEquals(1, block.getTransactionCount());
        assertSame(tx, block.getTransactions().get(0));
    }

    // -- isChainValid - tamper detection ---------------------------------------

    @Test
    void isChainValid_storedHashCorrupted_returnsFalse() throws Exception {
        chain.createBlock(initTx(ASSET_A));

        // Corrupt the stored currentHash of block 1 via reflection (simulates DB tampering)
        Block block1 = chain.getChain().get(1);
        Field f = Block.class.getDeclaredField("currentHash");
        f.setAccessible(true);
        f.set(block1, "0".repeat(64)); // fake hash that won't match recompute

        assertFalse(chain.isChainValid());
    }

    @Test
    void isChainValid_chainBreak_previousHashLinkBroken_returnsFalse() {
        // Build a chain where block 1's previousHash does NOT point to block 0
        Blockchain broken = new Blockchain(true); // empty constructor
        Block b0 = Block.genesis();
        b0.finalise();

        Block b1 = new Block(1, "0000wronglink0000000000000000000000000000000000000000000000000000", System.currentTimeMillis());
        b1.addTransaction(initTx(ASSET_A));
        b1.finalise();

        broken.addBlock(b0);
        broken.addBlock(b1);

        assertFalse(broken.isChainValid());
    }

    @Test
    void isChainValid_hashCorruptionAndChainBreakAreTestedIndependently() {
        // This test ensures the two tamper types are distinguishable: we already test
        // each separately above; here we confirm a valid chain returns true as a baseline.
        chain.createBlock(initTx(ASSET_A));
        chain.createBlock(initTx(ASSET_B));
        assertTrue(chain.isChainValid());
    }

    // -- getLatestTransactionForAsset ------------------------------------------

    @Test
    void getLatestTransactionForAsset_unknownAsset_returnsNull() {
        assertNull(chain.getLatestTransactionForAsset("nonexistent-asset"));
    }

    @Test
    void getLatestTransactionForAsset_singleTransaction_returnsThatTransaction() {
        InitiateTransaction tx = initTx(ASSET_A);
        chain.createBlock(tx);
        assertSame(tx, chain.getLatestTransactionForAsset(ASSET_A));
    }

    @Test
    void getLatestTransactionForAsset_multipleTransactions_returnsLastOne() {
        chain.createBlock(initTx(ASSET_A));

        CustodyTransferTransaction secondTx = new CustodyTransferTransaction(ASSET_A, "sPK", "cPK", System.currentTimeMillis());
        secondTx.setSignature("sig2");
        chain.createBlock(secondTx);

        assertSame(secondTx, chain.getLatestTransactionForAsset(ASSET_A));
    }

    @Test
    void getLatestTransactionForAsset_doesNotReturnTransactionFromDifferentAsset() {
        InitiateTransaction txA = initTx(ASSET_A);
        InitiateTransaction txB = initTx(ASSET_B);
        chain.createBlock(txA);
        chain.createBlock(txB);

        assertSame(txA, chain.getLatestTransactionForAsset(ASSET_A));
        assertSame(txB, chain.getLatestTransactionForAsset(ASSET_B));
    }

    // -- getAllTransactionsForAsset ---------------------------------------------

    @Test
    void getAllTransactionsForAsset_unknownAsset_returnsEmptyList() {
        assertTrue(chain.getAllTransactionsForAsset("ghost-asset").isEmpty());
    }

    @Test
    void getAllTransactionsForAsset_returnsAllTransactionsInOrder() {
        InitiateTransaction tx1 = initTx(ASSET_A);
        CustodyTransferTransaction tx2 = new CustodyTransferTransaction(ASSET_A, "sPK", "cPK", System.currentTimeMillis());
        tx2.setSignature("s2");
        DeliveryTransaction tx3 = new DeliveryTransaction(ASSET_A, "rPK", "DELIVERED", System.currentTimeMillis());
        tx3.setSignature("s3");

        chain.createBlock(tx1);
        chain.createBlock(tx2);
        chain.createBlock(tx3);

        List<Transaction> history = chain.getAllTransactionsForAsset(ASSET_A);
        assertEquals(3, history.size());
        assertSame(tx1, history.get(0));
        assertSame(tx2, history.get(1));
        assertSame(tx3, history.get(2));
    }

    @Test
    void getAllTransactionsForAsset_onlyReturnsTransactionsForRequestedAsset() {
        chain.createBlock(initTx(ASSET_A));
        chain.createBlock(initTx(ASSET_B));
        chain.createBlock(initTx(ASSET_A));

        assertEquals(2, chain.getAllTransactionsForAsset(ASSET_A).size());
        assertEquals(1, chain.getAllTransactionsForAsset(ASSET_B).size());
    }

    // -- getChain immutability -------------------------------------------------

    @Test
    void getChain_returnsUnmodifiableList() {
        List<Block> blocks = chain.getChain();
        assertThrows(UnsupportedOperationException.class, () -> blocks.add(Block.genesis()));
    }
}














