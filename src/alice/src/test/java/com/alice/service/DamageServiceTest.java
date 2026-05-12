package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.DamageReportTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.security.KeyPair;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class DamageServiceTest {

    private DamageService damageService;
    private CapturingApiClient mockApiClient;

    private String reporterPK;
    private String reporterSK;
    private String assetId;

    private static class CapturingApiClient extends ApiClient {
        DamageReportTransaction capturedTx;
        boolean simulateFailure = false;

        @Override
        public String reportDamage(DamageReportTransaction tx) throws IOException {
            this.capturedTx = tx;
            if (simulateFailure) throw new IOException("Report damage failed (500): Server error");
            return "mock-damage-tx-hash";
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        damageService = new DamageService(mockApiClient);

        KeyPair reporterKP = CryptoUtil.generateKeyPair();
        reporterPK = CryptoUtil.publicKeyToHex(reporterKP.getPublic());
        reporterSK = CryptoUtil.privateKeyToHex(reporterKP.getPrivate());

        assetId = UUID.randomUUID().toString();
    }

    @Test
    void reportDamage_validInputs_returnsTxHash() throws Exception {
        String result = damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        assertEquals("mock-damage-tx-hash", result);
    }

    @Test
    void reportDamage_validInputs_signatureVerifiesAgainstReporterPK() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        DamageReportTransaction tx = mockApiClient.capturedTx;
        assertTrue(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), reporterPK));
    }

    @Test
    void reportDamage_wrongPrivateKey_signatureDoesNotVerifyAgainstReporterPK() throws Exception {
        String wrongSK = CryptoUtil.privateKeyToHex(CryptoUtil.generateKeyPair().getPrivate());
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", wrongSK);
        DamageReportTransaction tx = mockApiClient.capturedTx;
        assertFalse(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), reporterPK));
    }

    @Test
    void reportDamage_validInputs_transactionTypeIsDamageFlag() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        assertEquals("DAMAGE_FLAG", mockApiClient.capturedTx.getType());
    }

    @Test
    void reportDamage_validInputs_transactionContainsCorrectReporterPK() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        assertEquals(reporterPK, mockApiClient.capturedTx.getReporterPK());
    }

    @Test
    void reportDamage_validInputs_damageDescriptionCapturedInTransaction() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        assertEquals("Screen cracked", mockApiClient.capturedTx.getDamageDescription());
    }

    @Test
    void reportDamage_validInputs_isDamagedIsTrue() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        assertTrue(mockApiClient.capturedTx.isDamaged());
    }

    @Test
    void reportDamage_validInputs_transactionContainsCorrectAssetId() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        assertEquals(assetId, mockApiClient.capturedTx.getAssetId());
    }

    @Test
    void reportDamage_validInputs_timestampIsRecent() throws Exception {
        long before = System.currentTimeMillis();
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        long txTimestamp = mockApiClient.capturedTx.getTimestamp();
        long after = System.currentTimeMillis();
        assertTrue(txTimestamp >= before);
        assertTrue(txTimestamp <= after);
    }

    @Test
    void reportDamage_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, () ->
            damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK)
        );
    }

    @Test
    void reportDamage_tamperedPayload_verificationFails() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        DamageReportTransaction tx = mockApiClient.capturedTx;
        assertFalse(CryptoUtil.verify(tx.formatPayload() + "tampered", tx.getSignature(), reporterPK));
    }

    @Test
    void reportDamage_twoCalls_differentTransactionIds() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        String txId1 = mockApiClient.capturedTx.getTransactionId();
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        String txId2 = mockApiClient.capturedTx.getTransactionId();
        assertNotEquals(txId1, txId2);
    }

    @Test
    void reportDamage_formatPayload_calledTwice_identicalOutput() throws Exception {
        damageService.reportDamage(assetId, reporterPK, "Screen cracked", reporterSK);
        DamageReportTransaction tx = mockApiClient.capturedTx;
        assertEquals(tx.formatPayload(), tx.formatPayload());
    }

    @Test
    void reportDamage_invalidPrivateKeyFormat_throwsException() {
        assertThrows(Exception.class, () ->
            damageService.reportDamage(assetId, reporterPK, "Screen cracked", "not_valid_hex")
        );
    }
}














