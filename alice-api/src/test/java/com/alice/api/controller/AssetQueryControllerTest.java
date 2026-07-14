package com.alice.api.controller;

import com.alice.api.db.AssetQueryDAO;
import com.alice.api.dto.AssetStatusResponse;
import com.alice.api.dto.AuditEntryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class AssetQueryControllerTest {

    private static final String ASSET_ID  = "550e8400-e29b-41d4-a716-446655440000";
    private static final String CALLER_PK = "callerPublicKey";

    private AssetQueryDAO mockDao;
    private AssetQueryController controller;

    private boolean simulateSqlException;
    private boolean simulateSecurityException;
    private boolean returnNullStatus;
    private boolean returnEmptyTrail;

    @BeforeEach
    void setUp() {
        simulateSqlException      = false;
        simulateSecurityException = false;
        returnNullStatus          = false;
        returnEmptyTrail          = false;

        mockDao = new AssetQueryDAO(null) {
            @Override
            public AssetStatusResponse getAssetStatus(String assetId, String callerPK) throws SQLException {
                if (simulateSqlException)      throw new SQLException("Simulated DB failure");
                if (simulateSecurityException) throw new SecurityException("Access denied: not a party to this shipment");
                if (returnNullStatus)          return null;
                return new AssetStatusResponse(
                    assetId, "IN_TRANSIT", false,
                    "holderPK", "Holder Name",
                    "senderPK", "Sender Name",
                    "receiverPK", "Receiver Name",
                    "{\"item\":\"Laptop\"}", 1000L, 2000L
                );
            }

            @Override
            public List<AuditEntryResponse> getAssetTrail(String assetId, String callerPK) throws SQLException {
                if (simulateSqlException)      throw new SQLException("Simulated DB failure");
                if (simulateSecurityException) throw new SecurityException("Access denied: not a party to this shipment");
                if (returnEmptyTrail)          return Collections.emptyList();
                return List.of(new AuditEntryResponse(
                    assetId, 1L, 1, 1, "GENESIS", 1000L,
                    "senderPK", "Sender Name",
                    null, null,
                    "sig", "txhash64chars00000000000000000000000000000000000000000000000000",
                    "blockhash64chars0000000000000000000000000000000000000000000000000",
                    1000L
                ));
            }
        };

        controller = new AssetQueryController(mockDao);
    }

    // ── UC-09: Get Asset Status ──────────────────────────────────────────────

    @Test
    void getStatus_found_returns200() {
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void getStatus_found_bodyIsStatusObject() {
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertInstanceOf(AssetStatusResponse.class, res.getBody());
        AssetStatusResponse body = (AssetStatusResponse) res.getBody();
        assertEquals("IN_TRANSIT", body.currentStatus());
        assertEquals("Holder Name", body.holderName());
    }

    @Test
    void getStatus_notFound_returns404() {
        returnNullStatus = true;
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    }

    @Test
    void getStatus_unauthorizedCaller_returns403() {
        simulateSecurityException = true;
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }

    @Test
    void getStatus_unauthorizedCaller_bodyContainsAccessDenied() {
        simulateSecurityException = true;
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertTrue(res.getBody().toString().contains("Access denied"));
    }

    @Test
    void getStatus_daoThrows_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void getStatus_daoThrows_bodyContainsDatabaseError() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getStatus(ASSET_ID, principal(CALLER_PK));
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated DB failure"));
    }

    // ── UC-10: View Audit Trail ──────────────────────────────────────────────

    @Test
    void getTrail_hasEntries_returns200() {
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @SuppressWarnings("unchecked")
    @Test
    void getTrail_hasEntries_bodyIsList() {
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertInstanceOf(List.class, res.getBody());
        List<AuditEntryResponse> body = (List<AuditEntryResponse>) res.getBody();
        assertEquals(1, body.size());
        assertEquals("GENESIS", body.get(0).txType());
    }

    @Test
    void getTrail_empty_returns404() {
        returnEmptyTrail = true;
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    }

    @Test
    void getTrail_unauthorizedCaller_returns403() {
        simulateSecurityException = true;
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }

    @Test
    void getTrail_unauthorizedCaller_bodyContainsAccessDenied() {
        simulateSecurityException = true;
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertTrue(res.getBody().toString().contains("Access denied"));
    }

    @Test
    void getTrail_daoThrows_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void getTrail_daoThrows_bodyContainsDatabaseError() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getTrail(ASSET_ID, principal(CALLER_PK));
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated DB failure"));
    }
}
