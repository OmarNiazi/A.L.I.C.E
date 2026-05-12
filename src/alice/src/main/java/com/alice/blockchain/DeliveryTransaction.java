package com.alice.blockchain;

public class DeliveryTransaction extends Transaction {

    private final String receiverPK;
    private final String deliveryStatus; // "DELIVERED" or "DELIVERED_DAMAGED"

    public DeliveryTransaction(String assetId, String receiverPK, String deliveryStatus, long timestamp) {
        super(assetId, "DELIVERY", timestamp);
        this.receiverPK     = receiverPK;
        this.deliveryStatus = deliveryStatus;
    }

    @Override
    public String formatPayload() {
        return "DELIVERY|" + assetId + "|" + receiverPK + "|" + deliveryStatus + "|" + timestamp;
    }

    public String getReceiverPK()     { return receiverPK; }
    public String getDeliveryStatus() { return deliveryStatus; }
}














