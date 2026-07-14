package com.alice.api.controller;

import com.alice.api.db.AdminDashboardDAO;
import com.alice.api.dto.AdminDashboardResponse;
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
class AdminDashboardControllerTest {

    private AdminDashboardController controller;
    private boolean simulateForbidden;
    private boolean simulateSqlException;
    private String capturedCallerPK;
    private AdminDashboardResponse stubResponse;

    @BeforeEach
    void setUp() {
        simulateForbidden = false;
        simulateSqlException = false;
        capturedCallerPK = null;
        stubResponse = new AdminDashboardResponse(
            12, 2, 8, 5, 3, 4, 1, "INTACT", 12, 1000L,
            1, "ALICE_Database", List.of(), List.of()
        );

        AdminDashboardDAO mockDao = new AdminDashboardDAO(null) {
            @Override
            public AdminDashboardResponse getDashboard(String callerPK) throws SQLException {
                capturedCallerPK = callerPK;
                if (simulateForbidden) throw new SecurityException("ADMIN role required");
                if (simulateSqlException) throw new SQLException("Simulated connection failure");
                return stubResponse;
            }
        };
        controller = new AdminDashboardController(mockDao);
    }

    @Test
    void getDashboard_admin_returns200WithSummary() {
        ResponseEntity<?> res = controller.getDashboard(principal("admin-pk"));
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertSame(stubResponse, res.getBody());
    }

    @Test
    void getDashboard_admin_forwardsCallerPK() {
        controller.getDashboard(principal("admin-pk"));
        assertEquals("admin-pk", capturedCallerPK);
    }

    @Test
    void getDashboard_nonAdmin_returns403WithMessage() {
        simulateForbidden = true;
        ResponseEntity<?> res = controller.getDashboard(principal("sender-pk"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("ADMIN"));
    }

    @Test
    void getDashboard_sqlException_returns500WithDetails() {
        simulateSqlException = true;
        ResponseEntity<?> res = controller.getDashboard(principal("admin-pk"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertTrue(res.getBody().toString().contains("Database error"));
        assertTrue(res.getBody().toString().contains("Simulated connection failure"));
    }
}
