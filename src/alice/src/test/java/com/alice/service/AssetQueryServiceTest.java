package com.alice.service;

import com.alice.api.ApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class AssetQueryServiceTest {

    private AssetQueryService service;
    private CapturingApiClient mockApiClient;

    private static class CapturingApiClient extends ApiClient {
        String capturedAssetId;
        String capturedCallerPK;
        boolean simulateStatusFailure = false;
        boolean simulateTrailFailure  = false;
        boolean returnNullStatus      = false;

        @Override
        public AssetStatusResult getAssetStatus(String assetId, String callerPK) throws IOException {
            this.capturedAssetId  = assetId;
            this.capturedCallerPK = callerPK;
            if (simulateStatusFailure) throw new IOException("Get asset status failed (500): Server error");
            if (returnNullStatus)      return null;
            return new AssetStatusResult(
                assetId, "IN_TRANSIT", false,
                "holderPK", "Holder",
                "senderPK", "Sender",
                "receiverPK", "Receiver",
                "{}", 1000L, 2000L
            );
        }

        @Override
        public List<AuditEntryResult> getAssetTrail(String assetId, String callerPK) throws IOException {
            this.capturedAssetId  = assetId;
            this.capturedCallerPK = callerPK;
            if (simulateTrailFailure) throw new IOException("Get asset trail failed (500): Server error");
            return List.of(new AuditEntryResult(
                assetId, 1L, 1, 1, "GENESIS", 1000L,
                "senderPK", "Sender",
                null, null,
                "sig", "txhash", "blockhash", 1000L
            ));
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        service       = new AssetQueryService(mockApiClient);
    }

    // -- UC-09: Get Asset Status ----------------------------------------------

    @Test
    void getAssetStatus_validId_returnsStatus() throws IOException {
        ApiClient.AssetStatusResult result = service.getAssetStatus(UUID.randomUUID().toString(), "callerPK");
        assertNotNull(result);
        assertEquals("IN_TRANSIT", result.currentStatus());
    }

    @Test
    void getAssetStatus_validId_assetIdForwardedToApiClient() throws IOException {
        String assetId = UUID.randomUUID().toString();
        service.getAssetStatus(assetId, "callerPK");
        assertEquals(assetId, mockApiClient.capturedAssetId);
    }

    @Test
    void getAssetStatus_validId_callerPKForwardedToApiClient() throws IOException {
        service.getAssetStatus(UUID.randomUUID().toString(), "myPublicKey");
        assertEquals("myPublicKey", mockApiClient.capturedCallerPK);
    }

    @Test
    void getAssetStatus_notFound_returnsNull() throws IOException {
        mockApiClient.returnNullStatus = true;
        assertNull(service.getAssetStatus(UUID.randomUUID().toString(), "callerPK"));
    }

    @Test
    void getAssetStatus_apiFailure_throwsIOException() {
        mockApiClient.simulateStatusFailure = true;
        assertThrows(IOException.class,
            () -> service.getAssetStatus(UUID.randomUUID().toString(), "callerPK"));
    }

    // -- UC-10: View Audit Trail ----------------------------------------------

    @Test
    void getAssetTrail_validId_returnsList() throws IOException {
        List<ApiClient.AuditEntryResult> trail =
            service.getAssetTrail(UUID.randomUUID().toString(), "callerPK");
        assertNotNull(trail);
        assertEquals(1, trail.size());
        assertEquals("GENESIS", trail.get(0).txType());
    }

    @Test
    void getAssetTrail_validId_assetIdForwardedToApiClient() throws IOException {
        String assetId = UUID.randomUUID().toString();
        service.getAssetTrail(assetId, "callerPK");
        assertEquals(assetId, mockApiClient.capturedAssetId);
    }

    @Test
    void getAssetTrail_validId_callerPKForwardedToApiClient() throws IOException {
        service.getAssetTrail(UUID.randomUUID().toString(), "myPublicKey");
        assertEquals("myPublicKey", mockApiClient.capturedCallerPK);
    }

    @Test
    void getAssetTrail_apiFailure_throwsIOException() {
        mockApiClient.simulateTrailFailure = true;
        assertThrows(IOException.class,
            () -> service.getAssetTrail(UUID.randomUUID().toString(), "callerPK"));
    }
}














