package com.alice.api.controller;

import com.alice.api.db.UserManagementDAO;
import com.alice.api.dto.ManagedUserResponse;
import com.alice.api.dto.UpdateUserRoleRequest;
import com.alice.api.dto.UpdateUserStatusRequest;
import com.alice.api.model.User;
import com.alice.api.security.SessionPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
public class UserManagementController {

    private final UserManagementDAO dao;

    public UserManagementController(UserManagementDAO dao) {
        this.dao = dao;
    }

    @GetMapping
    public ResponseEntity<?> listUsers(
            @AuthenticationPrincipal SessionPrincipal principal) {
        try {
            List<ManagedUserResponse> users = dao.listUsers(principal.publicKey());
            return ResponseEntity.ok(users);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }

    @PatchMapping("/role")
    public ResponseEntity<?> updateRole(
                                        @AuthenticationPrincipal SessionPrincipal principal,
                                        @RequestBody UpdateUserRoleRequest request) {
        try {
            User.Role role = User.Role.valueOf(request.role());
            boolean updated = dao.updateRole(
                principal.publicKey(), request.targetPublicKey(), role);
            if (!updated) return ResponseEntity.notFound().build();
            return ResponseEntity.ok("Role updated");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Invalid role: " + request.role());
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }

    @PatchMapping("/status")
    public ResponseEntity<?> updateStatus(
                                          @AuthenticationPrincipal SessionPrincipal principal,
                                          @RequestBody UpdateUserStatusRequest request) {
        try {
            User.AccountStatus accountStatus = User.AccountStatus.valueOf(request.accountStatus());
            boolean updated = dao.updateStatus(
                principal.publicKey(), request.targetPublicKey(), accountStatus);
            if (!updated) return ResponseEntity.notFound().build();
            return ResponseEntity.ok("Status updated");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Invalid account status: " + request.accountStatus());
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Database error: " + e.getMessage());
        }
    }
}
