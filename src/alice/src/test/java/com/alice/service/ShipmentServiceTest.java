package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.blockchain.InitiateTransaction;
import com.alice.model.ShipmentAsset;
import com.alice.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class ShipmentServiceTest {

    private ShipmentService shipmentService;
    private CapturingApiClient mockApiClient;

    private User sender;
    private String senderPK;
    private String senderSK;
    private String receiverPK;

    // Custom mock to capture the exact tx passed
    private static class CapturingApiClient extends ApiClient {
        InitiateTransaction capturedTx;
        String capturedMetadataJson;
        boolean simulateFailure = false;

        @Override
        public boolean initiateShipment(InitiateTransaction tx, String metadataJson) {
            this.capturedTx = tx;
            this.capturedMetadataJson = metadataJson;
            return !simulateFailure;
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        shipmentService = new ShipmentService(mockApiClient);

        KeyPair senderKP = CryptoUtil.generateKeyPair();
        senderPK = CryptoUtil.publicKeyToHex(senderKP.getPublic());
        senderSK = CryptoUtil.privateKeyToHex(senderKP.getPrivate());

        sender = new User(senderPK, "alice", "Alice", User.Role.SENDER);

        KeyPair receiverKP = CryptoUtil.generateKeyPair();
        receiverPK = CryptoUtil.publicKeyToHex(receiverKP.getPublic());
    }

    @Test
    void initiateShipment_validInputs_returnsValidAssetId_UUID() throws Exception {
        String assetId = shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        assertNotNull(assetId);
        assertDoesNotThrow(() -> UUID.fromString(assetId));
    }

    @Test
    void initiateShipment_validInputs_capturesTransactionInApi() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{\"test\":true}", senderSK);
        assertNotNull(mockApiClient.capturedTx);
        assertEquals("{\"test\":true}", mockApiClient.capturedMetadataJson);
    }

    @Test
    void initiateShipment_validInputs_transactionTypeIsGenesis() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        assertEquals("GENESIS", mockApiClient.capturedTx.getType());
    }

    @Test
    void initiateShipment_validInputs_transactionContainsCorrectSenderPK() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        assertEquals(senderPK, mockApiClient.capturedTx.getSenderPK());
    }

    @Test
    void initiateShipment_validInputs_transactionContainsCorrectReceiverPK() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        assertEquals(receiverPK, mockApiClient.capturedTx.getReceiverPK());
    }

    @Test
    void initiateShipment_validInputs_transactionContainsCorrectAssetId() throws Exception {
        String assetId = shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        assertEquals(assetId, mockApiClient.capturedTx.getAssetId());
    }

    @Test
    void initiateShipment_validInputs_timestampIsRecent() throws Exception {
        long before = System.currentTimeMillis();
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        long txTimestamp = mockApiClient.capturedTx.getTimestamp();
        long after = System.currentTimeMillis();

        assertTrue(txTimestamp >= before);
        assertTrue(txTimestamp <= after);
    }

    @Test
    void initiateShipment_validInputs_signatureIsValidForSenderPK() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        InitiateTransaction tx = mockApiClient.capturedTx;

        boolean isValid = CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), senderPK);
        assertTrue(isValid, "Cryptographic signature should verify against sender public key");
    }

    @Test
    void initiateShipment_metadataIsHashedInPayload_payloadSizeDoesNotScaleWithMetadata() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        int smallPayloadLength = mockApiClient.capturedTx.formatPayload().length();

        String largeMetadata = "{\"data\":\"" + "A".repeat(10000) + "\"}";
        shipmentService.initiateShipment(sender, receiverPK, largeMetadata, senderSK);
        int largePayloadLength = mockApiClient.capturedTx.formatPayload().length();

        assertEquals(smallPayloadLength, largePayloadLength, "Payload length should remain constant due to metadata hashing");
    }

    @Test
    void initiateShipment_emptyMetadata_payloadHashedProperlyAndSignatureValid() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "", senderSK);
        InitiateTransaction tx = mockApiClient.capturedTx;
        assertTrue(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), senderPK));
    }

    @Test
    void initiateShipment_specialCharsInMetadata_signatureValid() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{\"chars\":\"!@#$%^&*()_+\"}", senderSK);
        InitiateTransaction tx = mockApiClient.capturedTx;
        assertTrue(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), senderPK));
    }

    @Test
    void initiateShipment_apiReturnsFalse_throwsIOExceptionWithExpectedMessage() {
        mockApiClient.simulateFailure = true;
        IOException e = assertThrows(IOException.class, () ->
            shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK)
        );
        assertEquals("Failed to initiate shipment via API", e.getMessage());
    }

    @Test
    void initiateShipment_mismatchedPrivateKey_verificationAgainstSenderPKFails() {
        String wrongSK = CryptoUtil.privateKeyToHex(CryptoUtil.generateKeyPair().getPrivate());

        assertDoesNotThrow(() -> shipmentService.initiateShipment(sender, receiverPK, "{}", wrongSK));

        InitiateTransaction tx = mockApiClient.capturedTx;
        boolean isVerified = CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), senderPK);
        assertFalse(isVerified, "Verification against sender's actual PK should fail if wrong SK was used");
    }

    @Test
    void initiateShipment_tamperedTransactionPayload_verificationFails() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        InitiateTransaction tx = mockApiClient.capturedTx;

        String tamperedPayload = tx.formatPayload() + "tampered";
        assertFalse(CryptoUtil.verify(tamperedPayload, tx.getSignature(), senderPK));
    }

    @Test
    void initiateShipment_twoCalls_generateDifferentAssetIds() throws Exception {
        String id1 = shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        String id2 = shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        assertNotEquals(id1, id2);
    }

    @Test
    void initiateShipment_twoCalls_generateDifferentTransactionIds() throws Exception {
        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        String txId1 = mockApiClient.capturedTx.getTransactionId();

        shipmentService.initiateShipment(sender, receiverPK, "{}", senderSK);
        String txId2 = mockApiClient.capturedTx.getTransactionId();

        assertNotEquals(txId1, txId2);
    }

    @Test
    void initiateShipment_invalidPrivateKeyFormat_throwsException() {
        assertThrows(Exception.class, () ->
            shipmentService.initiateShipment(sender, receiverPK, "{}", "not_a_valid_hex")
        );
    }

    @Test
    void initiateShipment_nullSender_throwsNullPointerException() {
        assertThrows(NullPointerException.class, () ->
            shipmentService.initiateShipment(null, receiverPK, "{}", senderSK)
        );
    }

    @Test
    void initiateShipment_nullReceiver_stillGeneratesValidSignature() throws Exception {
        shipmentService.initiateShipment(sender, null, "{}", senderSK);
        InitiateTransaction tx = mockApiClient.capturedTx;
        assertTrue(CryptoUtil.verify(tx.formatPayload(), tx.getSignature(), senderPK));
    }
}















