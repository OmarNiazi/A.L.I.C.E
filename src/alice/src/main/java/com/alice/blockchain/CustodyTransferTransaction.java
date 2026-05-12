package com.alice.blockchain;

public class CustodyTransferTransaction extends Transaction {

    private final String fromPK;
    private final String toPK;

    public CustodyTransferTransaction(String assetId, String fromPK, String toPK, long timestamp) {
        super(assetId, "CUSTODY_TRANSFER", timestamp);
        this.fromPK = fromPK;
        this.toPK   = toPK;
    }

    @Override
    public String formatPayload() {
        return "CUSTODY_TRANSFER|" + assetId + "|" + fromPK + "|" + toPK + "|" + timestamp;
    }

    public String getFromPK() { return fromPK; }
    public String getToPK()   { return toPK; }
}














