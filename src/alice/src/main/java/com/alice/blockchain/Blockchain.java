package com.alice.blockchain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Blockchain {

    private final List<Block> chain = new ArrayList<>();

    // Fresh chain - initialised with a genesis block
    public Blockchain() {
        Block genesis = Block.genesis();
        genesis.finalise();
        chain.add(genesis);
    }

    // Reconstruction from DB - caller adds blocks via addBlock()
    public Blockchain(boolean loadFromDb) {
        // intentionally empty; blocks added externally by BlockDAO
    }

    public Block getLatestBlock() {
        return chain.get(chain.size() - 1);
    }

    // Creates a new block containing a single transaction and appends it to the chain
    public Block createBlock(Transaction tx) {
        Block block = new Block(chain.size(), getLatestBlock().getCurrentHash(), System.currentTimeMillis());
        block.addTransaction(tx);
        block.finalise();
        chain.add(block);
        return block;
    }

    // Append a pre-built block (used when loading from DB or receiving a mined block)
    public void addBlock(Block block) {
        chain.add(block);
    }

    // UC-11: verify every block's stored hash matches its recomputed hash and links correctly
    public boolean isChainValid() {
        for (int i = 1; i < chain.size(); i++) {
            Block current  = chain.get(i);
            Block previous = chain.get(i - 1);
            if (!current.getCurrentHash().equals(current.computeHash()))          return false;
            if (!current.getPreviousHash().equals(previous.getCurrentHash()))     return false;
        }
        return true;
    }

    // UC-09: latest recorded state transaction for an asset (newest block first)
    public Transaction getLatestTransactionForAsset(String assetId) {
        for (int i = chain.size() - 1; i >= 0; i--) {
            for (Transaction tx : chain.get(i).getTransactions()) {
                if (tx.getAssetId().equals(assetId)) return tx;
            }
        }
        return null;
    }

    // UC-10: full chronological history for an asset
    public List<Transaction> getAllTransactionsForAsset(String assetId) {
        List<Transaction> result = new ArrayList<>();
        for (Block block : chain) {
            for (Transaction tx : block.getTransactions()) {
                if (tx.getAssetId().equals(assetId)) result.add(tx);
            }
        }
        return result;
    }

    public int          size()     { return chain.size(); }
    public List<Block>  getChain() { return Collections.unmodifiableList(chain); }
}














