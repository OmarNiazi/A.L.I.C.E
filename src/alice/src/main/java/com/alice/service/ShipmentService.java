package com.alice.service;

import com.alice.blockchain.Block;
import com.alice.blockchain.Blockchain;
import com.alice.blockchain.InitiateTransaction;
import com.alice.blockchain.Wallet;
import com.alice.model.ShipmentAsset;
import com.alice.model.User;
import com.alice.api.ApiClient;

import java.io.IOException;
import java.security.PrivateKey;

public class ShipmentService {

    private final ApiClient apiClient;

    public ShipmentService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /**
     * UC-03: Initiate Shipment
     * 1. Create ShipmentAsset model
     * 2. Create InitiateTransaction
     * 3. Sign transaction with sender's private key
     * 4. Wrap in Block (Blockchain handles linking)
     * 5. Push block to API
     */
    public String initiateShipment(User sender, String receiverPublicKey, String metadataJson, String privateKeyHex) throws Exception {
        // 1. Create model for UI state tracking (though primary state is blockchain)
        ShipmentAsset asset = new ShipmentAsset(sender.getPublicKey(), receiverPublicKey, metadataJson);

        // 2. Create Transaction
        InitiateTransaction tx = new InitiateTransaction(
                asset.getAssetId(),
                sender.getPublicKey(),
                receiverPublicKey,
                metadataJson,
                asset.getGenesisTimestamp()
        );

        // 3. Sign
        PrivateKey sk = com.alice.blockchain.CryptoUtil.hexToPrivateKey(privateKeyHex);
        Wallet wallet = new Wallet(sender.getPublicKey(), sk);
        String signature = wallet.sign(tx.formatPayload());
        tx.setSignature(signature);

        // 4. Create Block & finalise
        // Note: For now, we assume standard single-transaction blocks as per project-design.md
        // We'll need to fetch the latest block from API first to link correctly if we don't have the chain cached.
        // For simplicity in this UC implementation, we assume the API handles consensus/ordering or
        // the client provides the expected height/prevHash.

        // TODO: ApiClient needs a way to POST blocks
        // For now, let's assume we send the signed transaction and metadata to the API,
        // and the API handles the Block packaging + DB insert to ensure consistency.

        boolean success = apiClient.initiateShipment(tx, metadataJson);

        if (success) {
            return asset.getAssetId();
        } else {
            throw new IOException("Failed to initiate shipment via API");
        }
    }
}















