package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.CustodyTransferTransaction;
import com.alice.blockchain.Wallet;

import java.io.IOException;
import java.security.PrivateKey;

public class CustodyService {

    private final ApiClient apiClient;

    public CustodyService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public ApiClient.CustodyContextResult getCustodyContext(String assetId, String callerPK)
            throws IOException {
        return apiClient.getCustodyContext(assetId, callerPK);
    }

    public String acceptCustody(String assetId, String fromPK, String courierPK, String privateKeyHex)
            throws Exception {
        CustodyTransferTransaction tx = new CustodyTransferTransaction(
            assetId, fromPK, courierPK, System.currentTimeMillis()
        );

        PrivateKey privateKey = CryptoUtil.hexToPrivateKey(privateKeyHex);
        Wallet wallet = new Wallet(courierPK, privateKey);
        tx.setSignature(wallet.sign(tx.formatPayload()));

        return apiClient.acceptCustody(tx);
    }
}












