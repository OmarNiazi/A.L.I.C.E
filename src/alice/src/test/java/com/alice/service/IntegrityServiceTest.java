package com.alice.service;

import com.alice.api.ApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class IntegrityServiceTest {

    private IntegrityService service;
    private CapturingApiClient mockApiClient;

    private static class CapturingApiClient extends ApiClient {
        String capturedCallerPK;
        boolean simulateFailure       = false;
        boolean simulateAccessDenied  = false;
        ApiClient.IntegrityCheckResult stub = new ApiClient.IntegrityCheckResult(
            "INTACT", 5, null, null, 1000L);
        List<ApiClient.IntegrityHistoryResult> historyStub = List.of(
            new ApiClient.IntegrityHistoryResult(
                "Alice Admin", 5, "INTACT", null, null, 2000L));

        @Override
        public IntegrityCheckResult runIntegrityCheck(String callerPK) throws IOException {
            this.capturedCallerPK = callerPK;
            if (simulateAccessDenied) throw new IOException("Access denied: ADMIN role required");
            if (simulateFailure)      throw new IOException("Integrity check failed (500): Server error");
            return stub;
        }

        @Override
        public List<IntegrityHistoryResult> getIntegrityHistory(String callerPK) throws IOException {
            this.capturedCallerPK = callerPK;
            if (simulateAccessDenied) throw new IOException("Access denied: ADMIN role required");
            if (simulateFailure) throw new IOException("Load integrity history failed (500): Server error");
            return historyStub;
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        service       = new IntegrityService(mockApiClient);
    }

    @Test
    void runIntegrityCheck_intact_returnsResult() throws IOException {
        ApiClient.IntegrityCheckResult r = service.runIntegrityCheck("admin-pk");
        assertNotNull(r);
        assertEquals("INTACT", r.result());
        assertEquals(5, r.blocksChecked());
        assertNull(r.mismatchedBlockHeight());
    }

    @Test
    void runIntegrityCheck_tampered_returnsResultWithHeight() throws IOException {
        mockApiClient.stub = new ApiClient.IntegrityCheckResult(
            "TAMPERED", 3, 2, "tx_hash mismatch at height 2, sequence 1", 1000L);
        ApiClient.IntegrityCheckResult r = service.runIntegrityCheck("admin-pk");
        assertEquals("TAMPERED", r.result());
        assertEquals(2, r.mismatchedBlockHeight());
        assertTrue(r.notes().contains("tx_hash"));
    }

    @Test
    void runIntegrityCheck_incomplete_returnsIncompleteResult() throws IOException {
        mockApiClient.stub = new ApiClient.IntegrityCheckResult(
            "INCOMPLETE", 4, 3, "payload_json missing at height 3, sequence 1", 1000L);
        ApiClient.IntegrityCheckResult r = service.runIntegrityCheck("admin-pk");
        assertEquals("INCOMPLETE", r.result());
    }

    @Test
    void runIntegrityCheck_callerPKForwardedToApiClient() throws IOException {
        service.runIntegrityCheck("myPublicKey");
        assertEquals("myPublicKey", mockApiClient.capturedCallerPK);
    }

    @Test
    void runIntegrityCheck_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, () -> service.runIntegrityCheck("admin-pk"));
    }

    @Test
    void runIntegrityCheck_accessDenied_throwsIOException() {
        mockApiClient.simulateAccessDenied = true;
        IOException ex = assertThrows(IOException.class,
            () -> service.runIntegrityCheck("non-admin-pk"));
        assertTrue(ex.getMessage().contains("Access denied"));
    }

    @Test
    void getHistory_realRows_returnsApiHistory() throws IOException {
        List<ApiClient.IntegrityHistoryResult> history = service.getHistory("admin-pk");
        assertEquals(1, history.size());
        assertEquals("INTACT", history.get(0).result());
        assertEquals("Alice Admin", history.get(0).performedByName());
    }

    @Test
    void getHistory_callerPK_forwardsToApiClient() throws IOException {
        service.getHistory("history-admin");
        assertEquals("history-admin", mockApiClient.capturedCallerPK);
    }

    @Test
    void getHistory_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        assertThrows(IOException.class, () -> service.getHistory("admin-pk"));
    }
}
