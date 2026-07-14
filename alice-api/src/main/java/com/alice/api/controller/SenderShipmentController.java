package com.alice.api.controller;

import com.alice.api.db.SenderDashboardDAO;
import com.alice.api.dto.SenderShipmentResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/sender/shipments")
public class SenderShipmentController {

    private final SenderDashboardDAO dao;

    public SenderShipmentController(SenderDashboardDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> getShipments(@RequestParam String callerPK) {
        try {
            List<SenderShipmentResponse> shipments = dao.getAllShipments(callerPK);
            return ResponseEntity.ok(shipments);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
