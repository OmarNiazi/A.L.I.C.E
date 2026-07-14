package com.alice.api.controller;

import com.alice.api.db.ShipmentDAO;
import com.alice.api.dto.ShipmentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class ShipmentControllerTest {

    private ShipmentDAO mockDao;
    private ShipmentController controller;
    private boolean simulateSqlException;
    private boolean simulateGenericException;
    private boolean simulateSecurityException;
    private boolean insertShipmentInvoked;

    @BeforeEach
    void setUp() {
        simulateSqlException = false;
        simulateGenericException = false;
        simulateSecurityException = false;
        insertShipmentInvoked = false;

        mockDao = new ShipmentDAO(null) {
            @Override
            public void insertShipment(String assetId, String senderPK, String receiverPK, String metadataJson, long timestamp, String signature, String payload) throws SQLException {
                insertShipmentInvoked = true;
                if (simulateSqlException) {
                    throw new SQLException("Simulated connection failure");
                }
                if (simulateGenericException) {
                    throw new RuntimeException("Simulated unexpected runtime exception");
                }
                if (simulateSecurityException) {
                    throw new SecurityException("SENDER or ADMIN role required");
                }
                if (assetId == null) throw new IllegalArgumentException("Asset ID null");
            }
        };
        controller = new ShipmentController(mockDao);
    }

    @Test
    void initiateShipment_validRequest_returnsOk200() {
        ShipmentRequest req = new ShipmentRequest("asset1", "sender", "recv", "{}", 1000L, "sig", "GENESIS|asset1|sender|recv|hash|1000");
        ResponseEntity<?> res = controller.initiateShipment(principal("sender"), req);
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void initiateShipment_sqlExceptionInDao_returns500() {
        simulateSqlException = true;
        ShipmentRequest req = new ShipmentRequest("asset1", "sender", "recv", "{}", 1000L, "sig", "GENESIS|asset1|sender|recv|hash|1000");
        ResponseEntity<?> res = controller.initiateShipment(principal("sender"), req);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void initiateShipment_sqlExceptionInDao_bodyContainsErrorMessage() {
        simulateSqlException = true;
        ShipmentRequest req = new ShipmentRequest("asset1", "sender", "recv", "{}", 1000L, "sig", "GENESIS|asset1|sender|recv|hash|1000");
        ResponseEntity<?> res = controller.initiateShipment(principal("sender"), req);
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void initiateShipment_runtimeExceptionInDao_returns500() {
        simulateGenericException = true;
        ShipmentRequest req = new ShipmentRequest("asset1", "sender", "recv", "{}", 1000L, "sig", "GENESIS|asset1|sender|recv|hash|1000");
        ResponseEntity<?> res = controller.initiateShipment(principal("sender"), req);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void initiateShipment_nullAssetId_throwsIllegalArgumentInDao_returns400() {
        ShipmentRequest req = new ShipmentRequest(null, "sender", "recv", "{}", 1000L, "sig", "GENESIS|null|sender|recv|hash|1000");
        ResponseEntity<?> res = controller.initiateShipment(principal("sender"), req);
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Asset ID null"));
    }

    @Test
    void initiateShipment_unauthorizedSender_returns403() {
        simulateSecurityException = true;
        ShipmentRequest req = new ShipmentRequest(
            "asset1", "sender", "recv", "{}", 1000L, "sig",
            "GENESIS|asset1|sender|recv|hash|1000");

        ResponseEntity<?> res = controller.initiateShipment(principal("sender"), req);

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("SENDER or ADMIN"));
    }

    @Test
    void initiateShipment_authenticatedUserMustMatchSignedSender() {
        ShipmentRequest req = new ShipmentRequest(
            "asset1", "sender", "recv", "{}", 1000L, "sig",
            "GENESIS|asset1|sender|recv|hash|1000");

        ResponseEntity<?> res = controller.initiateShipment(principal("attackerPK"), req);

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertFalse(insertShipmentInvoked);
    }
}
