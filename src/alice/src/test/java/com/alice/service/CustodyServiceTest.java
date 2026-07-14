package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.CustodyTransferTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.security.KeyPair;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class CustodyServiceTest {

    private CustodyService custodyService;
    private CapturingApiClient mockApiClient;

    private String courierPK;
    private String courierSK;
    private String fromPK;
    private String assetId;

    private static class CapturingApiClient extends ApiClient {
        CustodyTransferTransaction capturedTx;
        String capturedContextAssetId;
        String capturedContextCallerPK;
        CustodyContextResult contextResult = new CustodyContextResult(
            "asset-123", "CREATED", "holder-pk", "Sender Name",
            "Sender Name", "Receiver Name"
        );
        boolean simulateFailure = false;

        @Override
        public CustodyContextResult getCustodyContext(String assetId, String callerPK)
                throws IOException {
            capturedContextAssetId = assetId;
            capturedContextCallerPK = callerPK;
            if (simulateFailure) {
                throw new IOException("Custody lookup failed (500): Server error");
            }
            return contextResult;
        }

        @Override
        public String acceptCustody(CustodyTransferTransaction tx) throws IOException {
            this.capturedTx = tx;
            if (simulateFailure) throw new IOException("Accept custody failed (500): Server error");
            return "mock-tx-hash";
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        custodyService = new CustodyService(mockApiClient);

        KeyPair courierKP = CryptoUtil.generateKeyPair();
        courierPK = CryptoUtil.publicKeyToHex(courierKP.getPublic());
        courierSK = CryptoUtil.privateKeyToHex(courierKP.getPrivate());

        KeyPair fromKP = CryptoUtil.generateKeyPair();
        fromPK = CryptoUtil.publicKeyToHex(fromKP.getPublic());

        assetId = UUID.randomUUID().toString();
    }

    @Test
    void acceptCustody_validInputs_returnsTxHash() throws Exception {
        String result = custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        assertEquals("mock-tx-hash", result);
    }

    @Test
    void acceptCustody_validInputs_signatureVerifiesAgainstCourierPK() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        CustodyTransferTransaction tx = mockApiClient.capturedTx;
        assertTrue(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), courierPK));
    }

    @Test
    void acceptCustody_wrongPrivateKey_signatureDoesNotVerifyAgainstCourierPK() throws Exception {
        String wrongSK = CryptoUtil.privateKeyToHex(CryptoUtil.generateKeyPair().getPrivate());
        custodyService.acceptCustody(assetId, fromPK, courierPK, wrongSK);
        CustodyTransferTransaction tx = mockApiClient.capturedTx;
        assertFalse(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), courierPK));
    }

    @Test
    void acceptCustody_validInputs_transactionTypeIsCustodyTransfer() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        assertEquals("CUSTODY_TRANSFER", mockApiClient.capturedTx.getType());
    }

    @Test
    void acceptCustody_validInputs_transactionContainsCorrectFromPK() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        assertEquals(fromPK, mockApiClient.capturedTx.getFromPK());
    }

    @Test
    void acceptCustody_validInputs_transactionContainsCorrectToPK() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        assertEquals(courierPK, mockApiClient.capturedTx.getToPK());
    }

    @Test
    void acceptCustody_validInputs_transactionContainsCorrectAssetId() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        assertEquals(assetId, mockApiClient.capturedTx.getAssetId());
    }

    @Test
    void acceptCustody_validInputs_timestampIsRecent() throws Exception {
        long before = System.currentTimeMillis();
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        long txTimestamp = mockApiClient.capturedTx.getTimestamp();
        long after = System.currentTimeMillis();
        assertTrue(txTimestamp >= before);
        assertTrue(txTimestamp <= after);
    }

    @Test
    void acceptCustody_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, () ->
            custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK)
        );
    }

    @Test
    void acceptCustody_tamperedPayload_verificationFails() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        CustodyTransferTransaction tx = mockApiClient.capturedTx;
        assertFalse(CryptoUtil.verify(tx.formatPayload() + "tampered", tx.getSignature(), courierPK));
    }

    @Test
    void acceptCustody_twoCalls_differentTransactionIds() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        String txId1 = mockApiClient.capturedTx.getTransactionId();
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        String txId2 = mockApiClient.capturedTx.getTransactionId();
        assertNotEquals(txId1, txId2);
    }

    @Test
    void acceptCustody_formatPayload_calledTwice_identicalOutput() throws Exception {
        custodyService.acceptCustody(assetId, fromPK, courierPK, courierSK);
        CustodyTransferTransaction tx = mockApiClient.capturedTx;
        assertEquals(tx.formatPayload(), tx.formatPayload());
    }

    @Test
    void acceptCustody_invalidPrivateKeyFormat_throwsException() {
        assertThrows(Exception.class, () ->
            custodyService.acceptCustody(assetId, fromPK, courierPK, "not_valid_hex")
        );
    }

    @Test
    void getCustodyContext_createdAsset_returnsContext() throws Exception {
        ApiClient.CustodyContextResult result =
            custodyService.getCustodyContext(assetId, courierPK);

        assertSame(mockApiClient.contextResult, result);
        assertEquals("CREATED", result.currentStatus());
        assertEquals("holder-pk", result.currentHolderPK());
    }

    @Test
    void getCustodyContext_forwardsAssetAndCaller() throws Exception {
        custodyService.getCustodyContext(assetId, courierPK);

        assertEquals(assetId, mockApiClient.capturedContextAssetId);
        assertEquals(courierPK, mockApiClient.capturedContextCallerPK);
    }

    @Test
    void getCustodyContext_missingAsset_returnsNull() throws Exception {
        mockApiClient.contextResult = null;

        assertNull(custodyService.getCustodyContext(assetId, courierPK));
    }

    @Test
    void getCustodyContext_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;

        assertThrows(IOException.class,
            () -> custodyService.getCustodyContext(assetId, courierPK));
    }
}













