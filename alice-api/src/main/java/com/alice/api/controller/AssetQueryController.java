package com.alice.api.controller;

import com.alice.api.db.AssetQueryDAO;
import com.alice.api.dto.AssetStatusResponse;
import com.alice.api.dto.AuditEntryResponse;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shipments")
public class AssetQueryController {

    private final AssetQueryDAO dao;

    public AssetQueryController(AssetQueryDAO dao) {
        this.dao = dao;
    }

    @GetMapping("/{assetId}/status")
    public ResponseEntity<?> getStatus(@PathVariable String assetId,
                                       @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            AssetStatusResponse status =
                dao.getAssetStatus(assetId, principal.publicKey());
            if (status == null) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(status);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }

    @GetMapping("/{assetId}/trail")
    public ResponseEntity<?> getTrail(@PathVariable String assetId,
                                      @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            List<AuditEntryResponse> trail =
                dao.getAssetTrail(assetId, principal.publicKey());
            if (trail.isEmpty()) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(trail);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
