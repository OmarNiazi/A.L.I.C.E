package com.alice.blockchain;

public class InitiateTransaction extends Transaction {

    private final String senderPK;
    private final String receiverPK;
    private final String metadataJson;

    public InitiateTransaction(String assetId, String senderPK, String receiverPK,
                                String metadataJson, long timestamp) {
        super(assetId, "GENESIS", timestamp);
        this.senderPK     = senderPK;
        this.receiverPK   = receiverPK;
        this.metadataJson = metadataJson;
    }

    @Override
    public String formatPayload() {
        // Hash the metadata so large JSON doesn't bloat the signed payload
        return "GENESIS|" + assetId + "|" + senderPK + "|" + receiverPK
                + "|" + CryptoUtil.sha256(metadataJson) + "|" + timestamp;
    }

    public String getSenderPK()    { return senderPK; }
    public String getReceiverPK()  { return receiverPK; }
    public String getMetadataJson(){ return metadataJson; }
}














