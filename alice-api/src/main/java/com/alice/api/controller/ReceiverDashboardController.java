package com.alice.api.controller;

import com.alice.api.db.ReceiverDashboardDAO;
import com.alice.api.dto.ReceiverDashboardResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/receiver/dashboard")
public class ReceiverDashboardController {

    private final ReceiverDashboardDAO dao;

    public ReceiverDashboardController(ReceiverDashboardDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> getDashboard(@RequestParam String callerPK) {
        try {
            ReceiverDashboardResponse response = dao.getDashboard(callerPK);
            return ResponseEntity.ok(response);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
