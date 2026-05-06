package com.alice.api.controller;

import com.alice.api.db.AssetQueryDAO;
import com.alice.api.dto.AssetStatusResponse;
import com.alice.api.dto.AuditEntryResponse;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<?> getStatus(@PathVariable String assetId) {
        try {
            AssetStatusResponse status = dao.getAssetStatus(assetId);
            if (status == null) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(status);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }

    @GetMapping("/{assetId}/trail")
    public ResponseEntity<?> getTrail(@PathVariable String assetId) {
        try {
            List<AuditEntryResponse> trail = dao.getAssetTrail(assetId);
            if (trail.isEmpty()) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(trail);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
