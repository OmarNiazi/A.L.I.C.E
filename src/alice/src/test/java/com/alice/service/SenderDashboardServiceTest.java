package com.alice.service;

import com.alice.api.ApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class SenderDashboardServiceTest {

    private SenderDashboardService service;
    private CapturingApiClient apiClient;

    private static class CapturingApiClient extends ApiClient {
        String capturedCallerPK;
        boolean simulateFailure;
        SenderDashboardResult dashboardStub = new SenderDashboardResult(
            12, 3, 7, 1, "asset-damaged", 2, 14, List.of());
        List<SenderShipmentRowResult> shipmentsStub = IntStream.range(0, 12)
            .mapToObj(i -> new SenderShipmentRowResult(
                "asset-" + i, "Receiver " + i, "Holder " + i,
                "CREATED", 1000L + i, i + 1))
            .toList();

        @Override
        public SenderDashboardResult getSenderDashboard(String callerPK) throws IOException {
            capturedCallerPK = callerPK;
            if (simulateFailure) throw new IOException("dashboard unavailable");
            return dashboardStub;
        }

        @Override
        public List<SenderShipmentRowResult> getSenderShipments(String callerPK) throws IOException {
            capturedCallerPK = callerPK;
            if (simulateFailure) throw new IOException("shipments unavailable");
            return shipmentsStub;
        }
    }

    @BeforeEach
    void setUp() {
        apiClient = new CapturingApiClient();
        service = new SenderDashboardService(apiClient);
    }

    @Test
    void getDashboard_success_returnsDashboard() throws IOException {
        ApiClient.SenderDashboardResult result = service.getDashboard("sender-pk");
        assertSame(apiClient.dashboardStub, result);
        assertEquals(12, result.totalShipments());
    }

    @Test
    void getShipments_moreThanDashboardLimit_returnsEveryRow() throws IOException {
        List<ApiClient.SenderShipmentRowResult> result = service.getShipments("sender-pk");
        assertEquals(12, result.size());
        assertEquals("asset-0", result.get(0).assetId());
        assertEquals("asset-11", result.get(11).assetId());
    }

    @Test
    void getShipments_callerPK_forwardsToApiClient() throws IOException {
        service.getShipments("specific-sender-pk");
        assertEquals("specific-sender-pk", apiClient.capturedCallerPK);
    }

    @Test
    void getShipments_apiFailure_throwsIOException() {
        apiClient.simulateFailure = true;
        IOException error = assertThrows(IOException.class,
            () -> service.getShipments("sender-pk"));
        assertTrue(error.getMessage().contains("shipments unavailable"));
    }
}
