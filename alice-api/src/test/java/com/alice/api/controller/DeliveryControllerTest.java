package com.alice.api.controller;

import com.alice.api.db.DeliveryDAO;
import com.alice.api.dto.DeliveryRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class DeliveryControllerTest {

    private DeliveryDAO mockDao;
    private DeliveryController controller;
    private boolean simulateSqlException;
    private boolean simulateGenericException;
    private boolean simulateIllegalArgument;
    private boolean simulateIllegalState;
    private boolean simulateSecurityException;
    private boolean confirmDeliveryInvoked;

    @BeforeEach
    void setUp() {
        simulateSqlException     = false;
        simulateGenericException = false;
        simulateIllegalArgument  = false;
        simulateIllegalState     = false;
        simulateSecurityException = false;
        confirmDeliveryInvoked = false;

        mockDao = new DeliveryDAO(null) {
            @Override
            public String confirmDelivery(String assetId, String receiverPK, String deliveryStatus,
                                          long timestamp, String signature, String payload) throws SQLException {
                confirmDeliveryInvoked = true;
                if (simulateSqlException)     throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime exception");
                if (simulateIllegalArgument)  throw new IllegalArgumentException("Asset not found: " + assetId);
                if (simulateSecurityException) throw new SecurityException("Caller is not the intended receiver");
                if (simulateIllegalState)     throw new IllegalStateException("Cannot confirm delivery from status CREATED");
                return "mocktxhash64charvalue000000000000000000000000000000000000000000";
            }
        };
        controller = new DeliveryController(mockDao);
    }

    private DeliveryRequest validReq() {
        return new DeliveryRequest(
            "550e8400-e29b-41d4-a716-446655440000",
            "receiverPK", "DELIVERED", 1000L,
            "sig",
            "DELIVERY|550e8400-e29b-41d4-a716-446655440000|receiverPK|DELIVERED|1000"
        );
    }

    @Test
    void confirmDelivery_validRequest_returns200() {
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void confirmDelivery_validRequest_bodyIsTxHash() {
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals("mocktxhash64charvalue000000000000000000000000000000000000000000", res.getBody());
    }

    @Test
    void confirmDelivery_illegalArgumentFromDao_returns400() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    }

    @Test
    void confirmDelivery_illegalArgumentFromDao_bodyContainsMessage() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertTrue(res.getBody().toString().contains("Asset not found"));
    }

    @Test
    void confirmDelivery_illegalStateFromDao_returns409() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    }

    @Test
    void confirmDelivery_illegalStateFromDao_bodyContainsMessage() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertTrue(res.getBody().toString().contains("Cannot confirm delivery"));
    }

    @Test
    void confirmDelivery_unauthorisedParty_returns403() {
        simulateSecurityException = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }

    @Test
    void confirmDelivery_damagedStatusRequest_returns200() {
        // The signed terminal status is passed through unchanged to the DAO.
        DeliveryRequest req = new DeliveryRequest(
            "550e8400-e29b-41d4-a716-446655440000",
            "receiverPK", "DELIVERED_DAMAGED", 1000L,
            "sig",
            "DELIVERY|550e8400-e29b-41d4-a716-446655440000|receiverPK|DELIVERED_DAMAGED|1000"
        );
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), req);
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void confirmDelivery_sqlExceptionFromDao_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void confirmDelivery_sqlExceptionFromDao_bodyContainsDatabaseError() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void confirmDelivery_runtimeExceptionFromDao_returns500() {
        simulateGenericException = true;
        ResponseEntity<?> res = controller.confirmDelivery(principal("receiverPK"), validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void confirmDelivery_authenticatedUserMustMatchSignedReceiver() {
        ResponseEntity<?> res = controller.confirmDelivery(principal("attackerPK"), validReq());

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertFalse(confirmDeliveryInvoked);
    }
}
