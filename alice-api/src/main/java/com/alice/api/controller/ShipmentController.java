package com.alice.api.controller;

import com.alice.api.db.ShipmentDAO;
import com.alice.api.dto.ShipmentRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {

    private final ShipmentDAO shipmentDAO;

    public ShipmentController(ShipmentDAO shipmentDAO) {
        this.shipmentDAO = shipmentDAO;
    }

    @PostMapping("/initiate")
    public ResponseEntity<?> initiateShipment(@RequestBody ShipmentRequest req) {
        try {
            shipmentDAO.insertShipment(
                req.assetId(),
                req.senderPK(),
                req.receiverPK(),
                req.metadataJson(),
                req.timestamp(),
                req.signature(),
                req.payload()
            );
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
