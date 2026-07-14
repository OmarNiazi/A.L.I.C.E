package com.alice.api.controller;

import com.alice.api.db.SenderDashboardDAO;
import com.alice.api.dto.SenderShipmentResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class SenderShipmentControllerTest {

    private SenderShipmentController controller;
    private String capturedCallerPK;
    private boolean simulateForbidden;
    private boolean simulateSqlException;
    private List<SenderShipmentResponse> shipments;

    @BeforeEach
    void setUp() {
        capturedCallerPK = null;
        simulateForbidden = false;
        simulateSqlException = false;
        shipments = IntStream.range(0, 12)
            .mapToObj(i -> new SenderShipmentResponse(
                "asset-" + i, "Receiver " + i, "Holder " + i,
                "CREATED", 1000L + i, i + 1))
            .toList();

        SenderDashboardDAO dao = new SenderDashboardDAO(null) {
            @Override
            public List<SenderShipmentResponse> getAllShipments(String callerPK)
                    throws SQLException {
                capturedCallerPK = callerPK;
                if (simulateForbidden) throw new SecurityException("Caller not recognised");
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                return shipments;
            }
        };
        controller = new SenderShipmentController(dao);
    }

    @Test
    void getShipments_moreThanDashboardLimit_returnsAllRows() {
        ResponseEntity<?> res = controller.getShipments(principal("sender-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertSame(shipments, res.getBody());
        assertEquals(12, ((List<?>) res.getBody()).size());
    }

    @Test
    void getShipments_senderPK_forwardsToDao() {
        controller.getShipments(principal("specific-sender-pk"));
        assertEquals("specific-sender-pk", capturedCallerPK);
    }

    @Test
    void getShipments_unknownCaller_returns403() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.getShipments(principal("unknown-pk"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("not recognised"));
    }

    @Test
    void getShipments_databaseFailure_returns500WithDetails() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getShipments(principal("sender-pk"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }
}
