package com.alice.api.controller;

import com.alice.api.db.CourierDashboardDAO;
import com.alice.api.dto.CourierDashboardResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class CourierDashboardControllerTest {

    private CourierDashboardController controller;
    private String capturedCallerPK;
    private boolean simulateForbidden;
    private boolean simulateSqlException;
    private CourierDashboardResponse dashboard;

    @BeforeEach
    void setUp() {
        capturedCallerPK = null;
        simulateForbidden = false;
        simulateSqlException = false;
        dashboard = new CourierDashboardResponse(
            1, 1, 4, 0, null,
            List.of(
                new CourierDashboardResponse.PackageRow(
                    "pickup-asset", "Sender", "Receiver", "CREATED", 2000L, 7),
                new CourierDashboardResponse.PackageRow(
                    "held-asset", "Sender", "Receiver", "IN_TRANSIT", 1000L, 6)
            )
        );

        CourierDashboardDAO dao = new CourierDashboardDAO(null) {
            @Override
            public CourierDashboardResponse getDashboard(String callerPK) throws SQLException {
                capturedCallerPK = callerPK;
                if (simulateForbidden) throw new SecurityException("Caller not recognised");
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                return dashboard;
            }
        };
        controller = new CourierDashboardController(dao);
    }

    @Test
    void getDashboard_pickupReady_includesCreatedPickupRow() {
        ResponseEntity<?> res = controller.getDashboard(principal("courier-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        CourierDashboardResponse body = (CourierDashboardResponse) res.getBody();
        assertEquals(1, body.pickupReadyCount());
        assertTrue(body.recentPackages().stream()
            .anyMatch(row -> "CREATED".equals(row.currentStatus())));
    }

    @Test
    void getDashboard_courierPK_forwardsToDao() {
        controller.getDashboard(principal("specific-courier-pk"));
        assertEquals("specific-courier-pk", capturedCallerPK);
    }

    @Test
    void getDashboard_unknownCaller_returns403() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.getDashboard(principal("unknown-pk"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }

    @Test
    void getDashboard_databaseFailure_returns500WithDetails() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getDashboard(principal("courier-pk"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }
}
