package com.alice.api.controller;

import com.alice.api.db.DamageDAO;
import com.alice.api.dto.DamageRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static com.alice.api.controller.TestSessionPrincipals.principal;

@Tag("unit")
class DamageControllerTest {

    private DamageDAO mockDao;
    private DamageController controller;
    private boolean simulateSqlException;
    private boolean simulateGenericException;
    private boolean simulateIllegalArgument;
    private boolean simulateIllegalState;
    private boolean simulateSecurityException;
    private boolean reportDamageInvoked;

    @BeforeEach
    void setUp() {
        simulateSqlException     = false;
        simulateGenericException = false;
        simulateIllegalArgument  = false;
        simulateIllegalState     = false;
        simulateSecurityException = false;
        reportDamageInvoked = false;

        mockDao = new DamageDAO(null) {
            @Override
            public String reportDamage(String assetId, String reporterPK, String damageDescription,
                                       long timestamp, String signature, String payload) throws SQLException {
                reportDamageInvoked = true;
                if (simulateSqlException)     throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime exception");
                if (simulateIllegalArgument)  throw new IllegalArgumentException("Asset not found: " + assetId);
                if (simulateSecurityException) throw new SecurityException("Caller is not authorised");
                if (simulateIllegalState)     throw new IllegalStateException("Cannot report damage from status CREATED");
                return "mocktxhash64charvalue000000000000000000000000000000000000000000";
            }
        };
        controller = new DamageController(mockDao);
    }

    private DamageRequest validReq() {
        return new DamageRequest(
            "550e8400-e29b-41d4-a716-446655440000",
            "reporterPK", "Screen cracked",
            1000L, "sig",
            "DAMAGE_FLAG|550e8400-e29b-41d4-a716-446655440000|reporterPK|true|descHash|1000"
        );
    }

    @Test
    void reportDamage_validRequest_returns200() {
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals(HttpStatus.OK, res.getStatusCode());
    }

    @Test
    void reportDamage_validRequest_bodyIsTxHash() {
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals("mocktxhash64charvalue000000000000000000000000000000000000000000", res.getBody());
    }

    @Test
    void reportDamage_illegalArgumentFromDao_returns400() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    }

    @Test
    void reportDamage_illegalArgumentFromDao_bodyContainsMessage() {
        simulateIllegalArgument = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertTrue(res.getBody().toString().contains("Asset not found"));
    }

    @Test
    void reportDamage_illegalStateFromDao_returns409() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    }

    @Test
    void reportDamage_illegalStateFromDao_bodyContainsMessage() {
        simulateIllegalState = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertTrue(res.getBody().toString().contains("Cannot report damage"));
    }

    @Test
    void reportDamage_unauthorisedParty_returns403() {
        simulateSecurityException = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }

    @Test
    void reportDamage_sqlExceptionFromDao_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void reportDamage_sqlExceptionFromDao_bodyContainsDatabaseError() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void reportDamage_runtimeExceptionFromDao_returns500() {
        simulateGenericException = true;
        ResponseEntity<?> res = controller.reportDamage(principal("reporterPK"), validReq());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void reportDamage_authenticatedUserMustMatchSignedReporter() {
        ResponseEntity<?> res = controller.reportDamage(principal("attackerPK"), validReq());

        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertFalse(reportDamageInvoked);
    }
}
