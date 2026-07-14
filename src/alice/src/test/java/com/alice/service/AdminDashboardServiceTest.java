package com.alice.service;

import com.alice.api.ApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class AdminDashboardServiceTest {

    private AdminDashboardService service;
    private CapturingApiClient mockApiClient;

    private static class CapturingApiClient extends ApiClient {
        boolean simulateFailure = false;
        ApiClient.AdminDashboardResult stub = new ApiClient.AdminDashboardResult(
            12, 2, 8, 5, 3, 4, 1, "INTACT", 12, 1000L,
            1, "ALICE_Database", List.of(), List.of());

        @Override
        public AdminDashboardResult getAdminDashboard() throws IOException {
            if (simulateFailure) throw new IOException("Load admin dashboard failed (500): Server error");
            return stub;
        }
    }

    @BeforeEach
    void setUp() {
        mockApiClient = new CapturingApiClient();
        service = new AdminDashboardService(mockApiClient);
    }

    @Test
    void getDashboard_success_returnsSummary() throws IOException {
        ApiClient.AdminDashboardResult result = service.getDashboard();
        assertEquals(12, result.blockHeight());
        assertEquals(8, result.activeAssets());
        assertEquals("INTACT", result.lastIntegrityResult());
    }

    @Test
    void getDashboard_apiFailure_throwsIOException() {
        mockApiClient.simulateFailure = true;
        IOException ex = assertThrows(IOException.class,
            service::getDashboard);
        assertTrue(ex.getMessage().contains("Load admin dashboard failed"));
    }
}
