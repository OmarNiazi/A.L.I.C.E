package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.DeliveryTransaction;
import com.alice.blockchain.Wallet;

import java.security.PrivateKey;

public class DeliveryService {

    private final ApiClient apiClient;

    public DeliveryService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public String confirmDelivery(String assetId, String receiverPK,
                                  String deliveryStatus, String privateKeyHex) throws Exception {
        DeliveryTransaction tx = new DeliveryTransaction(
            assetId, receiverPK, deliveryStatus, System.currentTimeMillis()
        );

        PrivateKey privateKey = CryptoUtil.hexToPrivateKey(privateKeyHex);
        Wallet wallet = new Wallet(receiverPK, privateKey);
        tx.setSignature(wallet.sign(tx.formatPayload()));

        return apiClient.confirmDelivery(tx);
    }
}














