package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.DamageReportTransaction;
import com.alice.blockchain.Wallet;

import java.security.PrivateKey;

public class DamageService {

    private final ApiClient apiClient;

    public DamageService(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public String reportDamage(String assetId, String reporterPK,
                               String damageDescription, String privateKeyHex) throws Exception {
        DamageReportTransaction tx = new DamageReportTransaction(
            assetId, reporterPK, true, damageDescription, System.currentTimeMillis()
        );

        PrivateKey privateKey = CryptoUtil.hexToPrivateKey(privateKeyHex);
        Wallet wallet = new Wallet(reporterPK, privateKey);
        tx.setSignature(wallet.sign(tx.formatPayload()));

        return apiClient.reportDamage(tx);
    }
}














