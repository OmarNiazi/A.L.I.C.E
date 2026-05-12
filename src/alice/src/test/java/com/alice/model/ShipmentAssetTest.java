package com.alice.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ShipmentAssetTest {

    private static final String SENDER_PK   = "senderPublicKey";
    private static final String RECEIVER_PK = "receiverPublicKey";
    private static final String METADATA    = "{\"item\":\"fragile parcel\"}";

    private ShipmentAsset asset;

    @BeforeEach
    void setUp() {
        asset = new ShipmentAsset(SENDER_PK, RECEIVER_PK, METADATA);
    }

    // -- Initial state ---------------------------------------------------------

    @Test
    void newAsset_statusIsCREATED() {
        assertEquals(ShipmentAsset.Status.CREATED, asset.getCurrentStatus());
    }

    @Test
    void newAsset_currentHolderIsSender() {
        assertEquals(SENDER_PK, asset.getCurrentHolderPK());
    }

    @Test
    void newAsset_isNotDamaged() {
        assertFalse(asset.isDamaged());
    }

    @Test
    void newAsset_assetIdIsNonNullAndNonEmpty() {
        assertNotNull(asset.getAssetId());
        assertFalse(asset.getAssetId().isEmpty());
    }

    @Test
    void newAsset_assetIdMatchesUuidFormat() {
        assertTrue(asset.getAssetId().matches(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
        ));
    }

    @Test
    void twoDistinctAssets_haveDifferentAssetIds() {
        ShipmentAsset other = new ShipmentAsset(SENDER_PK, RECEIVER_PK, METADATA);
        assertNotEquals(asset.getAssetId(), other.getAssetId());
    }

    @Test
    void newAsset_genesisTimestampIsPositive() {
        assertTrue(asset.getGenesisTimestamp() > 0);
    }

    @Test
    void newAsset_intendedReceiverPKMatchesInput() {
        assertEquals(RECEIVER_PK, asset.getIntendedReceiverPK());
    }

    @Test
    void newAsset_senderPKMatchesInput() {
        assertEquals(SENDER_PK, asset.getSenderPK());
    }

    @Test
    void newAsset_metadataJsonMatchesInput() {
        assertEquals(METADATA, asset.getMetadataJson());
    }

    // -- transferTo (UC-04) ----------------------------------------------------

    @Test
    void transferTo_statusBecomesIN_TRANSIT() {
        asset.transferTo("courierPK");
        assertEquals(ShipmentAsset.Status.IN_TRANSIT, asset.getCurrentStatus());
    }

    @Test
    void transferTo_currentHolderBecomesNewHolder() {
        asset.transferTo("courierPK");
        assertEquals("courierPK", asset.getCurrentHolderPK());
    }

    @Test
    void transferTo_doesNotChangeDamagedFlag() {
        asset.transferTo("courierPK");
        assertFalse(asset.isDamaged());
    }

    @Test
    void transferTo_doesNotChangeIntendedReceiver() {
        asset.transferTo("courierPK");
        assertEquals(RECEIVER_PK, asset.getIntendedReceiverPK());
    }

    // -- confirmDelivery (UC-05) -----------------------------------------------

    @Test
    void confirmDelivery_notDamaged_statusBecomeDELIVERED() {
        asset.confirmDelivery(false);
        assertEquals(ShipmentAsset.Status.DELIVERED, asset.getCurrentStatus());
    }

    @Test
    void confirmDelivery_notDamaged_holderBecomesIntendedReceiver() {
        asset.confirmDelivery(false);
        assertEquals(RECEIVER_PK, asset.getCurrentHolderPK());
    }

    @Test
    void confirmDelivery_notDamaged_isDamagedRemainesFalse() {
        asset.confirmDelivery(false);
        assertFalse(asset.isDamaged());
    }

    @Test
    void confirmDelivery_damaged_statusBecomesDELIVERED_DAMAGED() {
        asset.confirmDelivery(true);
        assertEquals(ShipmentAsset.Status.DELIVERED_DAMAGED, asset.getCurrentStatus());
    }

    @Test
    void confirmDelivery_damaged_holderBecomesIntendedReceiver() {
        asset.confirmDelivery(true);
        assertEquals(RECEIVER_PK, asset.getCurrentHolderPK());
    }

    @Test
    void confirmDelivery_damaged_isDamagedBecomesTrue() {
        asset.confirmDelivery(true);
        assertTrue(asset.isDamaged());
    }

    // -- flagDamage (UC-06) ----------------------------------------------------

    @Test
    void flagDamage_onCreatedAsset_statusBecomesDAMAGED() {
        asset.flagDamage();
        assertEquals(ShipmentAsset.Status.DAMAGED, asset.getCurrentStatus());
    }

    @Test
    void flagDamage_onInTransitAsset_statusBecomesDAMAGED() {
        asset.transferTo("courierPK");
        asset.flagDamage();
        assertEquals(ShipmentAsset.Status.DAMAGED, asset.getCurrentStatus());
    }

    @Test
    void flagDamage_setsDamagedFlagToTrue() {
        asset.flagDamage();
        assertTrue(asset.isDamaged());
    }

    @Test
    void flagDamage_onDeliveredAsset_statusStaysDELIVERED() {
        // Delivery is final - flagging damage after delivery must not demote the status
        asset.confirmDelivery(false);
        asset.flagDamage();
        assertEquals(ShipmentAsset.Status.DELIVERED, asset.getCurrentStatus());
    }

    @Test
    void flagDamage_onDeliveredAsset_setsDamagedFlagToTrue() {
        asset.confirmDelivery(false);
        asset.flagDamage();
        assertTrue(asset.isDamaged());
    }

    @Test
    void flagDamage_onDeliveredDamagedAsset_statusStaysDELIVERED_DAMAGED() {
        asset.confirmDelivery(true);
        asset.flagDamage();
        assertEquals(ShipmentAsset.Status.DELIVERED_DAMAGED, asset.getCurrentStatus());
    }

    @Test
    void flagDamage_doesNotChangeCurrentHolder() {
        asset.transferTo("courierPK");
        asset.flagDamage();
        assertEquals("courierPK", asset.getCurrentHolderPK());
    }

    // -- DB reconstruction constructor -----------------------------------------

    @Test
    void dbConstructor_allFieldsMatchInputs() {
        long ts = 1_700_000_000_000L;
        ShipmentAsset loaded = new ShipmentAsset(
            "fixed-uuid", SENDER_PK, RECEIVER_PK, METADATA,
            "courierPK", ShipmentAsset.Status.IN_TRANSIT, false, ts
        );
        assertEquals("fixed-uuid",                  loaded.getAssetId());
        assertEquals(SENDER_PK,                     loaded.getSenderPK());
        assertEquals(RECEIVER_PK,                   loaded.getIntendedReceiverPK());
        assertEquals(METADATA,                      loaded.getMetadataJson());
        assertEquals("courierPK",                   loaded.getCurrentHolderPK());
        assertEquals(ShipmentAsset.Status.IN_TRANSIT, loaded.getCurrentStatus());
        assertFalse(loaded.isDamaged());
        assertEquals(ts,                            loaded.getGenesisTimestamp());
    }
}














