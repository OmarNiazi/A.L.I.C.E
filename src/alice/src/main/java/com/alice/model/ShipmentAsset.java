package com.alice.model;

import java.util.UUID;

public class ShipmentAsset {

    public enum Status { CREATED, IN_TRANSIT, DELIVERED, DAMAGED, DELIVERED_DAMAGED }

    private final String assetId;
    private final String senderPK;
    private final String intendedReceiverPK;
    private final String metadataJson;
    private final long   genesisTimestamp;

    private String currentHolderPK;
    private Status currentStatus;
    private boolean isDamaged;

    // For creating a new shipment
    public ShipmentAsset(String senderPK, String intendedReceiverPK, String metadataJson) {
        this.assetId             = UUID.randomUUID().toString();
        this.senderPK            = senderPK;
        this.intendedReceiverPK  = intendedReceiverPK;
        this.metadataJson        = metadataJson;
        this.genesisTimestamp    = System.currentTimeMillis();
        this.currentHolderPK     = senderPK;
        this.currentStatus       = Status.CREATED;
        this.isDamaged           = false;
    }

    // For reconstructing from DB
    public ShipmentAsset(String assetId, String senderPK, String intendedReceiverPK,
                          String metadataJson, String currentHolderPK,
                          Status currentStatus, boolean isDamaged, long genesisTimestamp) {
        this.assetId            = assetId;
        this.senderPK           = senderPK;
        this.intendedReceiverPK = intendedReceiverPK;
        this.metadataJson       = metadataJson;
        this.currentHolderPK    = currentHolderPK;
        this.currentStatus      = currentStatus;
        this.isDamaged          = isDamaged;
        this.genesisTimestamp   = genesisTimestamp;
    }

    // UC-04: courier accepts custody
    public void transferTo(String newHolderPK) {
        this.currentHolderPK = newHolderPK;
        this.currentStatus   = Status.IN_TRANSIT;
    }

    // UC-05: receiver confirms delivery
    public void confirmDelivery(boolean damaged) {
        this.isDamaged       = damaged;
        this.currentStatus   = damaged ? Status.DELIVERED_DAMAGED : Status.DELIVERED;
        this.currentHolderPK = intendedReceiverPK;
    }

    // UC-06: flag damage without final delivery
    public void flagDamage() {
        this.isDamaged = true;
        if (currentStatus != Status.DELIVERED && currentStatus != Status.DELIVERED_DAMAGED) {
            this.currentStatus = Status.DAMAGED;
        }
    }

    public String  getAssetId()             { return assetId; }
    public String  getSenderPK()            { return senderPK; }
    public String  getIntendedReceiverPK()  { return intendedReceiverPK; }
    public String  getMetadataJson()        { return metadataJson; }
    public long    getGenesisTimestamp()    { return genesisTimestamp; }
    public String  getCurrentHolderPK()    { return currentHolderPK; }
    public Status  getCurrentStatus()      { return currentStatus; }
    public boolean isDamaged()             { return isDamaged; }

    @Override
    public String toString() {
        return "[" + assetId + "] status=" + currentStatus + " holder=" + currentHolderPK;
    }
}














