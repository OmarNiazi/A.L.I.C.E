package com.alice.api.controller;

import com.alice.api.db.DeliveryDAO;
import com.alice.api.dto.DeliveryRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
public class DeliveryController {

    private final DeliveryDAO deliveryDAO;

    public DeliveryController(DeliveryDAO deliveryDAO) {
        this.deliveryDAO = deliveryDAO;
    }

    @PostMapping("/delivery/confirm")
    public ResponseEntity<?> confirmDelivery(@RequestBody DeliveryRequest req) {
        try {
            String txHash = deliveryDAO.confirmDelivery(
                req.assetId(),
                req.receiverPK(),
                req.deliveryStatus(),
                req.timestamp(),
                req.signature(),
                req.payload()
            );
            return ResponseEntity.ok(txHash);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
