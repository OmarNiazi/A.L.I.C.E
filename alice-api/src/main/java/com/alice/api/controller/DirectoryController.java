package com.alice.api.controller;

import com.alice.api.db.UserManagementDAO;
import com.alice.api.dto.ManagedUserResponse;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/**
 * Public user directory accessible to all authenticated users.
 * Used for public key lookup in transaction dialogs.
 */
@RestController
@RequestMapping("/api/directory")
public class DirectoryController {

    private final UserManagementDAO dao;

    public DirectoryController(UserManagementDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> getDirectory(
            @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            List<ManagedUserResponse> users = dao.listUsersDirectory(principal.publicKey());
            return ResponseEntity.ok(users);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (SQLException e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error: " + e.getMessage());
        }
    }
}
