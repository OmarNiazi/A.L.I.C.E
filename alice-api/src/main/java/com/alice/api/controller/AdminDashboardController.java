package com.alice.api.controller;

import com.alice.api.db.AdminDashboardDAO;
import com.alice.api.dto.AdminDashboardResponse;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    private final AdminDashboardDAO dao;

    public AdminDashboardController(AdminDashboardDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> getDashboard(
            @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            AdminDashboardResponse response = dao.getDashboard(principal.publicKey());
            return ResponseEntity.ok(response);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
