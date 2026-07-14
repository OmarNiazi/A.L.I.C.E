package com.alice.api.controller;

import com.alice.api.db.CustodyDAO;
import com.alice.api.dto.CustodyContextResponse;
import com.alice.api.dto.CustodyRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
public class CustodyController {

    private final CustodyDAO custodyDAO;

    public CustodyController(CustodyDAO custodyDAO) {
        this.custodyDAO = custodyDAO;
    }

    @GetMapping("/custody/context/{assetId}")
    public ResponseEntity<?> getCustodyContext(@PathVariable String assetId,
                                               @RequestParam String callerPK) {
        try {
            CustodyContextResponse context = custodyDAO.getCustodyContext(assetId, callerPK);
            if (context == null) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(context);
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

    @PostMapping("/custody/accept")
    public ResponseEntity<?> acceptCustody(@RequestBody CustodyRequest req) {
        try {
            String txHash = custodyDAO.acceptCustody(
                req.assetId(),
                req.fromPK(),
                req.toPK(),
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
