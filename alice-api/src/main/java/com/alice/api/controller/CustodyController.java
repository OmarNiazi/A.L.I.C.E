package com.alice.api.controller;

import com.alice.api.db.CustodyDAO;
import com.alice.api.dto.CustodyContextResponse;
import com.alice.api.dto.CustodyRequest;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
                                               @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            CustodyContextResponse context =
                custodyDAO.getCustodyContext(assetId, principal.publicKey());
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
    public ResponseEntity<?> acceptCustody(
            @AuthenticationPrincipal SessionPrincipal principal,
            @RequestBody CustodyRequest req) {
        try {
            principal.requireSigner(req.toPK(), "toPK");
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
