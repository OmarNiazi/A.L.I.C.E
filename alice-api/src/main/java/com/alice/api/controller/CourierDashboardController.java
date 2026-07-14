package com.alice.api.controller;

import com.alice.api.db.CourierDashboardDAO;
import com.alice.api.dto.CourierDashboardResponse;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/courier/dashboard")
public class CourierDashboardController {

    private final CourierDashboardDAO dao;

    public CourierDashboardController(CourierDashboardDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> getDashboard(
            @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            CourierDashboardResponse response = dao.getDashboard(principal.publicKey());
            return ResponseEntity.ok(response);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
