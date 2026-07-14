package com.alice.api.controller;

import com.alice.api.db.IntegrityDAO;
import com.alice.api.dto.IntegrityCheckResponse;
import com.alice.api.dto.IntegrityHistoryResponse;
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
class IntegrityControllerTest {

    private IntegrityDAO mockDao;
    private IntegrityController controller;
    private boolean simulateSqlException;
    private boolean simulateGenericException;
    private boolean simulateForbidden;
    private boolean simulateUnknownCaller;
    private IntegrityCheckResponse stubResponse;
    private List<IntegrityHistoryResponse> historyStub;
    private String capturedCallerPK;
    private int capturedLimit;

    @BeforeEach
    void setUp() {
        simulateSqlException = false;
        simulateGenericException = false;
        simulateForbidden = false;
        simulateUnknownCaller = false;
        stubResponse = new IntegrityCheckResponse("INTACT", 5, null, null, 1000L);
        historyStub = List.of(new IntegrityHistoryResponse(
            9L, 2000L, "admin-pk", "Alice Admin", 5,
            "INTACT", null, null));
        capturedCallerPK = null;
        capturedLimit = 0;

        mockDao = new IntegrityDAO(null) {
            @Override
            public IntegrityCheckResponse runCheck(String callerPK) throws SQLException {
                capturedCallerPK = callerPK;
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime");
                if (simulateForbidden) throw new SecurityException("ADMIN role required");
                if (simulateUnknownCaller) throw new SecurityException("Caller not recognised");
                return stubResponse;
            }

            @Override
            public List<IntegrityHistoryResponse> getHistory(String callerPK, int limit)
                    throws SQLException {
                capturedCallerPK = callerPK;
                capturedLimit = limit;
                if (limit < 1 || limit > 100) {
                    throw new IllegalArgumentException("limit must be between 1 and 100");
                }
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                if (simulateGenericException) throw new RuntimeException("Simulated runtime");
                if (simulateForbidden) throw new SecurityException("ADMIN role required");
                if (simulateUnknownCaller) throw new SecurityException("Caller not recognised");
                return historyStub;
            }
        };
        controller = new IntegrityController(mockDao);
    }

    @Test
    void runCheck_intact_returns200WithBody() {
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertSame(stubResponse, res.getBody());
    }

    @Test
    void runCheck_intact_callerPKForwardedToDao() {
        controller.runCheck(principal("admin-pk"));
        assertEquals("admin-pk", capturedCallerPK);
    }

    @Test
    void runCheck_tampered_returns200WithMismatchHeight() {
        stubResponse = new IntegrityCheckResponse(
            "TAMPERED", 3, 2, "tx_hash mismatch at height 2, sequence 1", 1000L);
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        IntegrityCheckResponse body = (IntegrityCheckResponse) res.getBody();
        assertEquals("TAMPERED", body.result());
        assertEquals(2, body.mismatchedBlockHeight());
        assertTrue(body.notes().contains("tx_hash"));
    }

    @Test
    void runCheck_incomplete_returns200WithIncompleteResult() {
        stubResponse = new IntegrityCheckResponse(
            "INCOMPLETE", 4, 3, "payload_json missing at height 3, sequence 1", 1000L);
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        IntegrityCheckResponse body = (IntegrityCheckResponse) res.getBody();
        assertEquals("INCOMPLETE", body.result());
    }

    @Test
    void runCheck_emptyChain_returns200WithZeroBlocksChecked() {
        stubResponse = new IntegrityCheckResponse("INTACT", 0, null, null, 1000L);
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        IntegrityCheckResponse body = (IntegrityCheckResponse) res.getBody();
        assertEquals(0, body.blocksChecked());
        assertEquals("INTACT", body.result());
    }

    @Test
    void runCheck_nonAdmin_returns403WithMessage() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.runCheck(principal("non-admin-pk"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("ADMIN"));
    }

    @Test
    void runCheck_unknownCaller_returns403() {
        simulateUnknownCaller = true;
        ResponseEntity<?> res = controller.runCheck(principal("unknown-pk"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("not recognised"));
    }

    @Test
    void runCheck_sqlException_returns500() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void runCheck_sqlException_bodyContainsErrorMessage() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }

    @Test
    void runCheck_runtimeException_returns500() {
        simulateGenericException = true;
        ResponseEntity<?> res = controller.runCheck(principal("admin-pk"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
    }

    @Test
    void getHistory_admin_returns200WithRealRows() {
        ResponseEntity<?> res = controller.getHistory(principal("admin-pk"), 25);
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertSame(historyStub, res.getBody());
        assertEquals("INTACT", historyStub.get(0).result());
        assertEquals("Alice Admin", historyStub.get(0).performedByName());
    }

    @Test
    void getHistory_arguments_forwardedToDao() {
        controller.getHistory(principal("history-admin"), 40);
        assertEquals("history-admin", capturedCallerPK);
        assertEquals(40, capturedLimit);
    }

    @Test
    void getHistory_nonAdmin_returns403() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.getHistory(principal("sender-pk"), 25);
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("ADMIN"));
    }

    @Test
    void getHistory_invalidLimit_returns400() {
        ResponseEntity<?> res = controller.getHistory(principal("admin-pk"), 101);
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("between 1 and 100"));
    }

    @Test
    void getHistory_databaseFailure_returns500WithDetails() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getHistory(principal("admin-pk"), 25);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }
}
