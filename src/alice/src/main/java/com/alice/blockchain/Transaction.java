package com.alice.blockchain;

import java.util.UUID;

public abstract class Transaction {

    protected final String transactionId;
    protected final String assetId;
    protected final String type;          // matches DB chk_tx_type values
    protected final long   timestamp;
    protected String signature;

    protected Transaction(String assetId, String type, long timestamp) {
        this.transactionId = UUID.randomUUID().toString();
        this.assetId       = assetId;
        this.type          = type;
        this.timestamp     = timestamp;
    }

    // Subclasses define the canonical string that gets signed and hashed
    public abstract String formatPayload();

    public void setSignature(String sig) { this.signature = sig; }

    // Hash of (payload + signature) - stored as tx_hash in DB
    public String computeHash() {
        return CryptoUtil.sha256(formatPayload() + (signature != null ? signature : ""));
    }

    public String getTransactionId() { return transactionId; }
    public String getAssetId()       { return assetId; }
    public String getType()          { return type; }
    public long   getTimestamp()     { return timestamp; }
    public String getSignature()     { return signature; }
}














