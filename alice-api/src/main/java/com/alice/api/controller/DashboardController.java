package com.alice.api.controller;

import com.alice.api.db.DashboardDAO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

@RestController
@RequestMapping("/api/admin")
public class DashboardController {

    private final DashboardDAO dashboardDAO;
    private final DataSource dataSource;

    public DashboardController(DashboardDAO dashboardDAO, DataSource dataSource) {
        this.dashboardDAO = dashboardDAO;
        this.dataSource = dataSource;
    }

    @GetMapping("/dashboard-summary")
    public ResponseEntity<?> getDashboardSummary(@RequestHeader("X-Caller-PK") String callerPK) {
        try (Connection conn = dataSource.getConnection()) {
            // Role check: only ADMINs can see the global dashboard
            String role = null;
            try (PreparedStatement ps = conn.prepareStatement("SELECT role FROM dbo.Users WHERE public_key = ?")) {
                ps.setString(1, callerPK);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) role = rs.getString("role");
                }
            }

            if (!"ADMIN".equals(role)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied: ADMIN role required");
            }

            return ResponseEntity.ok(dashboardDAO.getDashboardSummary());
        } catch (SQLException e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping("/sender-dashboard")
    public ResponseEntity<?> getSenderDashboard(@RequestHeader("X-Caller-PK") String callerPK) {
        try (Connection conn = dataSource.getConnection()) {
            // Role check: only SENDERs can see this dashboard
            String role = null;
            try (PreparedStatement ps = conn.prepareStatement("SELECT role FROM dbo.Users WHERE public_key = ?")) {
                ps.setString(1, callerPK);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) role = rs.getString("role");
                }
            }

            if (!"SENDER".equals(role)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied: SENDER role required");
            }

            return ResponseEntity.ok(dashboardDAO.getSenderDashboard(callerPK));
        } catch (SQLException e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping("/directory")
    public ResponseEntity<?> getDirectory(@RequestHeader("X-Caller-PK") String callerPK) {
        try (Connection conn = dataSource.getConnection()) {
            // Role check: only ADMINs can see the directory
            String role = null;
            try (PreparedStatement ps = conn.prepareStatement("SELECT role FROM dbo.Users WHERE public_key = ?")) {
                ps.setString(1, callerPK);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) role = rs.getString("role");
                }
            }

            if (!"ADMIN".equals(role)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied: ADMIN role required");
            }

            return ResponseEntity.ok(dashboardDAO.getDirectory());
        } catch (SQLException e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }
}
