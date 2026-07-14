package com.alice.api.controller;

import com.alice.api.db.CustodyDAO;
import com.alice.api.dto.CustodyContextResponse;
import com.alice.api.dto.CustodyRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class CustodyControllerTest {

    private CustodyDAO mockDao;
    private CustodyController controller;
    private boolean simulateSqlException;
    private boolean simulateGenericException;
    private boolean simulateIllegalArgument;
    private boolean simulateIllegalState;
    private boolean simulateSecurityException;
    private boolean returnNullContext;
    private boolean acceptCustodyInvoked;

    @BeforeEach
    void setUp() {
        simulateSqlException    = false;
        simulateGenericException = false;
        simulateIllegalArgument  = false;
        simulateIllegalState     = false;
        simulateSecurityException = false;
        returnNullContext = false;
        acceptCustodyInvoked = false;

        mockDao = new CustodyDAO(null) {
            @Override
            public CustodyContextResponse getCustodyContext(String assetId, String callerPK)
                    throws SQLException {
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime exception");
                if (simulateSecurityException) {
                    throw new SecurityException("COURIER or ADMIN role required");
                }
                if (simulateIllegalState) {
                    throw new IllegalStateException("Cannot accept custody from status DELIVERED");
                }
                if (returnNullContext) return null;
                return new CustodyContextResponse(
                    assetId, "CREATED", "holderPK", "Sender Name",
                    "Sender Name", "Receiver Name"
                );
            }

            @Override
            public String acceptCustody(String assetId, String fromPK, String toPK,
                                        long timestamp, String signature, String payload) throws SQLException {
                acceptCustodyInvoked = true;
                if (simulateSqlException)    throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime exception");
                if (simulateIllegalArgument)  throw new IllegalArgumentException("Asset not found: " + assetId);
                if (simulateSecurityException) throw new SecurityException("COURIER or ADMIN role required");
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
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void acceptCustody_validRequest_bodyIsTxHash() {
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertEquals("mocktxhash64charvalue000000000000000000000000000000000000000000", res.getBody());
    }

    @Test
    void acceptCustody_illegalArgumentFromDao_returns400() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    }

    @Test
    void acceptCustody_illegalArgumentFromDao_bodyContainsMessage() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertTrue(res.getBody().toString().contains("Asset not found"));
    }

    @Test
    void acceptCustody_illegalStateFromDao_returns409() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    }

    @Test
    void acceptCustody_illegalStateFromDao_bodyContainsMessage() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertTrue(res.getBody().toString().contains("Cannot accept custody"));
    }

    @Test
    void acceptCustody_forbiddenRecipient_returns403() {
        simulateSecurityException = true;

        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("COURIER or ADMIN"));
    }

    @Test
    void acceptCustody_sqlExceptionFromDao_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void acceptCustody_sqlExceptionFromDao_bodyContainsDatabaseError() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void acceptCustody_runtimeExceptionFromDao_returns500() {
        simulateGenericException = true;
        ResponseEntity<?> res = controller.acceptCustody(principal("toPK"), validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void acceptCustody_authenticatedUserMustMatchSignedRecipient() {
        ResponseEntity<?> res = controller.acceptCustody(principal("attackerPK"), validReq());

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertFalse(acceptCustodyInvoked);
    }

    @Test
    void getCustodyContext_validRequest_returns200AndContext() {
        ResponseEntity<?> res = controller.getCustodyContext("asset-123", principal("courierPK"));

        assertEquals(HttpStatus.OK, res.getStatusCode());
        CustodyContextResponse context = (CustodyContextResponse) res.getBody();
        assertNotNull(context);
        assertEquals("asset-123", context.assetId());
        assertEquals("CREATED", context.currentStatus());
        assertEquals("holderPK", context.currentHolderPK());
    }

    @Test
    void getCustodyContext_missingAsset_returns404() {
        returnNullContext = true;

        ResponseEntity<?> res = controller.getCustodyContext("missing", principal("courierPK"));

        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    }

    @Test
    void getCustodyContext_forbiddenCaller_returns403() {
        simulateSecurityException = true;

        ResponseEntity<?> res = controller.getCustodyContext("asset-123", principal("senderPK"));

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("COURIER or ADMIN"));
    }

    @Test
    void getCustodyContext_terminalState_returns409() {
        simulateIllegalState = true;

        ResponseEntity<?> res = controller.getCustodyContext("asset-123", principal("courierPK"));

        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("DELIVERED"));
    }

    @Test
    void getCustodyContext_databaseFailure_returns500WithDetail() {
        simulateSqlException = true;

        ResponseEntity<?> res = controller.getCustodyContext("asset-123", principal("courierPK"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }
}
