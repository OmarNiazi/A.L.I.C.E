package com.alice.blockchain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Block {

    private static final String GENESIS_PREV_HASH = "0".repeat(64);

    private final int    height;
    private final String previousHash;
    private final long   timestamp;
    private final List<Transaction> transactions = new ArrayList<>();
    private String currentHash; // set by finalise() once all transactions are added

    public Block(int height, String previousHash, long timestamp) {
        this.height       = height;
        this.previousHash = previousHash;
        this.timestamp    = timestamp;
    }

    public static Block genesis() {
        return new Block(0, GENESIS_PREV_HASH, System.currentTimeMillis());
    }

    public void addTransaction(Transaction tx) {
        transactions.add(tx);
    }

    // SHA-256 over concatenated tx hashes - single-tx blocks collapse to that tx's hash
    public String computeMerkleRoot() {
        if (transactions.isEmpty()) return CryptoUtil.sha256("");
        StringBuilder sb = new StringBuilder();
        for (Transaction tx : transactions) sb.append(tx.computeHash());
        return CryptoUtil.sha256(sb.toString());
    }

    public String computeHash() {
        return CryptoUtil.sha256(height + previousHash + computeMerkleRoot() + timestamp);
    }

    // Must be called after all transactions are added; locks in currentHash
    public void finalise() {
        this.currentHash = computeHash();
    }

    public int    getHeight()         { return height; }
    public String getPreviousHash()   { return previousHash; }
    public String getCurrentHash()    { return currentHash; }
    public long   getTimestamp()      { return timestamp; }
    public String getMerkleRoot()     { return computeMerkleRoot(); }
    public int    getTransactionCount(){ return transactions.size(); }
    public List<Transaction> getTransactions() { return Collections.unmodifiableList(transactions); }
}














