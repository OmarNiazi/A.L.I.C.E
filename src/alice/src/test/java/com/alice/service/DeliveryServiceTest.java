package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.DeliveryTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.security.KeyPair;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class DeliveryServiceTest {

    private DeliveryService deliveryService;
    private CapturingApiClient mockApiClient;

    private String receiverPK;
    private String receiverSK;
    private String assetId;

    private static class CapturingApiClient extends ApiClient {
        DeliveryTransaction capturedTx;
        boolean simulateFailure = false;

        @Override
        public String confirmDelivery(DeliveryTransaction tx) throws IOException {
            this.capturedTx = tx;
            if (simulateFailure) throw new IOException("Confirm delivery failed (500): Server error");
            return "mock-delivery-tx-hash";
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        deliveryService = new DeliveryService(mockApiClient);

        KeyPair receiverKP = CryptoUtil.generateKeyPair();
        receiverPK = CryptoUtil.publicKeyToHex(receiverKP.getPublic());
        receiverSK = CryptoUtil.privateKeyToHex(receiverKP.getPrivate());

        assetId = UUID.randomUUID().toString();
    }

    @Test
    void confirmDelivery_validInputs_returnsTxHash() throws Exception {
        String result = deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        assertEquals("mock-delivery-tx-hash", result);
    }

    @Test
    void confirmDelivery_validInputs_signatureVerifiesAgainstReceiverPK() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        DeliveryTransaction tx = mockApiClient.capturedTx;
        assertTrue(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), receiverPK));
    }

    @Test
    void confirmDelivery_wrongPrivateKey_signatureDoesNotVerifyAgainstReceiverPK() throws Exception {
        String wrongSK = CryptoUtil.privateKeyToHex(CryptoUtil.generateKeyPair().getPrivate());
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", wrongSK);
        DeliveryTransaction tx = mockApiClient.capturedTx;
        assertFalse(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), receiverPK));
    }

    @Test
    void confirmDelivery_validInputs_transactionTypeIsDelivery() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        assertEquals("DELIVERY", mockApiClient.capturedTx.getType());
    }

    @Test
    void confirmDelivery_validInputs_transactionContainsCorrectReceiverPK() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        assertEquals(receiverPK, mockApiClient.capturedTx.getReceiverPK());
    }

    @Test
    void confirmDelivery_deliveredStatus_capturedInTransaction() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        assertEquals("DELIVERED", mockApiClient.capturedTx.getDeliveryStatus());
    }

    @Test
    void confirmDelivery_deliveredDamagedStatus_capturedInTransaction() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED_DAMAGED", receiverSK);
        assertEquals("DELIVERED_DAMAGED", mockApiClient.capturedTx.getDeliveryStatus());
    }

    @Test
    void confirmDelivery_validInputs_transactionContainsCorrectAssetId() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        assertEquals(assetId, mockApiClient.capturedTx.getAssetId());
    }

    @Test
    void confirmDelivery_validInputs_timestampIsRecent() throws Exception {
        long before = System.currentTimeMillis();
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        long txTimestamp = mockApiClient.capturedTx.getTimestamp();
        long after = System.currentTimeMillis();
        assertTrue(txTimestamp >= before);
        assertTrue(txTimestamp <= after);
    }

    @Test
    void confirmDelivery_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, () ->
            deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK)
        );
    }

    @Test
    void confirmDelivery_tamperedPayload_verificationFails() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        DeliveryTransaction tx = mockApiClient.capturedTx;
        assertFalse(CryptoUtil.verify(tx.formatPayload() + "tampered", tx.getSignature(), receiverPK));
    }

    @Test
    void confirmDelivery_twoCalls_differentTransactionIds() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        String txId1 = mockApiClient.capturedTx.getTransactionId();
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        String txId2 = mockApiClient.capturedTx.getTransactionId();
        assertNotEquals(txId1, txId2);
    }

    @Test
    void confirmDelivery_formatPayload_calledTwice_identicalOutput() throws Exception {
        deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", receiverSK);
        DeliveryTransaction tx = mockApiClient.capturedTx;
        assertEquals(tx.formatPayload(), tx.formatPayload());
    }

    @Test
    void confirmDelivery_invalidPrivateKeyFormat_throwsException() {
        assertThrows(Exception.class, () ->
            deliveryService.confirmDelivery(assetId, receiverPK, "DELIVERED", "not_valid_hex")
        );
    }
}














