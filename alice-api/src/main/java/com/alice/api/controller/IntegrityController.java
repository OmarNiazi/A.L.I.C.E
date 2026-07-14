package com.alice.api.controller;

import com.alice.api.db.IntegrityDAO;
import com.alice.api.dto.IntegrityCheckResponse;
import com.alice.api.dto.IntegrityHistoryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/integrity")
public class IntegrityController {

    private final IntegrityDAO dao;

    public IntegrityController(IntegrityDAO dao) {
        this.dao = dao;
    }

    @PostMapping("/check")
    public ResponseEntity<?> runCheck(@RequestParam String callerPK) {
        try {
            IntegrityCheckResponse r = dao.runCheck(callerPK);
            return ResponseEntity.ok(r);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }

    @GetMapping("/history")
    public ResponseEntity<?> getHistory(@RequestParam String callerPK,
                                        @RequestParam(defaultValue = "25") int limit) {
        try {
            List<IntegrityHistoryResponse> history = dao.getHistory(callerPK, limit);
            return ResponseEntity.ok(history);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
