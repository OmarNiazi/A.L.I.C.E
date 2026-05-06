package com.alice.api.controller;

import com.alice.api.db.CustodyDAO;
import com.alice.api.dto.CustodyRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class CustodyControllerTest {

    private CustodyDAO mockDao;
    private CustodyController controller;
    private boolean simulateSqlException;
    private boolean simulateGenericException;
    private boolean simulateIllegalArgument;
    private boolean simulateIllegalState;

    @BeforeEach
    void setUp() {
        simulateSqlException    = false;
        simulateGenericException = false;
        simulateIllegalArgument  = false;
        simulateIllegalState     = false;

        mockDao = new CustodyDAO(null) {
            @Override
            public String acceptCustody(String assetId, String fromPK, String toPK,
                                        long timestamp, String signature, String payload) throws SQLException {
                if (simulateSqlException)    throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime exception");
                if (simulateIllegalArgument)  throw new IllegalArgumentException("Asset not found: " + assetId);
                if (simulateIllegalState)     throw new IllegalStateException("Cannot accept custody from status DELIVERED");
                return "mocktxhash64charvalue000000000000000000000000000000000000000000";
            }
        };
        controller = new CustodyController(mockDao);
    }

    private CustodyRequest validReq() {
        return new CustodyRequest(
            "550e8400-e29b-41d4-a716-446655440000",
            "fromPK", "toPK", 1000L,
            "sig",
            "CUSTODY_TRANSFER|550e8400-e29b-41d4-a716-446655440000|fromPK|toPK|1000"
        );
    }

    @Test
    void acceptCustody_validRequest_returns200() {
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void acceptCustody_validRequest_bodyIsTxHash() {
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertEquals("mocktxhash64charvalue000000000000000000000000000000000000000000", res.getBody());
    }

    @Test
    void acceptCustody_illegalArgumentFromDao_returns400() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    }

    @Test
    void acceptCustody_illegalArgumentFromDao_bodyContainsMessage() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertTrue(res.getBody().toString().contains("Asset not found"));
    }

    @Test
    void acceptCustody_illegalStateFromDao_returns409() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    }

    @Test
    void acceptCustody_illegalStateFromDao_bodyContainsMessage() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertTrue(res.getBody().toString().contains("Cannot accept custody"));
    }

    @Test
    void acceptCustody_sqlExceptionFromDao_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void acceptCustody_sqlExceptionFromDao_bodyContainsDatabaseError() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void acceptCustody_runtimeExceptionFromDao_returns500() {
        simulateGenericException = true;
        ResponseEntity<?> res = controller.acceptCustody(validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }
}
