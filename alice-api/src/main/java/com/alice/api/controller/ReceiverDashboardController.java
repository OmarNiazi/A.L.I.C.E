package com.alice.api.controller;

import com.alice.api.db.ReceiverDashboardDAO;
import com.alice.api.dto.ReceiverDashboardResponse;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/receiver/dashboard")
public class ReceiverDashboardController {

    private final ReceiverDashboardDAO dao;

    public ReceiverDashboardController(ReceiverDashboardDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> getDashboard(
            @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            ReceiverDashboardResponse response = dao.getDashboard(principal.publicKey());
            return ResponseEntity.ok(response);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
