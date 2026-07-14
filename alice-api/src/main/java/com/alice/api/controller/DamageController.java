package com.alice.api.controller;

import com.alice.api.db.DamageDAO;
import com.alice.api.dto.DamageRequest;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
public class DamageController {

    private final DamageDAO damageDAO;

    public DamageController(DamageDAO damageDAO) {
        this.damageDAO = damageDAO;
    }

    @PostMapping("/damage/report")
    public ResponseEntity<?> reportDamage(
            @AuthenticationPrincipal SessionPrincipal principal,
            @RequestBody DamageRequest req) {
        try {
            principal.requireSigner(req.reporterPK(), "reporterPK");
            String txHash = damageDAO.reportDamage(
                req.assetId(),
                req.reporterPK(),
                req.damageDescription(),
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
