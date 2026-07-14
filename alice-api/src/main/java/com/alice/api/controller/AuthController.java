package com.alice.api.controller;

import com.alice.api.dto.LoginRequest;
import com.alice.api.dto.LoginResponse;
import com.alice.api.dto.RegisterRequest;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.security.SessionPrincipal;
import com.alice.api.service.AuthService;
import com.alice.api.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;

    public AuthController(AuthService authService, SessionService sessionService) {
        this.authService = authService;
        this.sessionService = sessionService;
    }

    // POST /api/auth/login
    // 200 LoginResponse | 401 invalid credentials | 500 DB error
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request,
                                   HttpServletRequest httpRequest) {
        try {
            UserResponse user = authService.login(request.getUsername(), request.getPassword());
            if (user == null) {
                return ResponseEntity.status(401).body("Invalid username or password.");
            }
            SessionService.IssuedSession session =
                sessionService.issue(user, httpRequest.getRemoteAddr());
            return ResponseEntity.ok(new LoginResponse(
                user, session.accessToken(), session.expiresAt()));
        } catch (SQLException e) {
            return ResponseEntity.status(500).body("Database error: " + e.getMessage());
        }
    }

    // POST /api/auth/register
    // Body: { "username": "...", "password": "...", "friendlyName": "...", "role": "SENDER" }
    // 200 RegisterResponse (includes privateKey and session) | 400 invalid input | 500 DB error
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request,
                                      HttpServletRequest httpRequest) {
        try {
            RegisterResponse response = authService.registerAndIssueSession(
                request.getUsername(),
                request.getPassword(),
                request.getFriendlyName(),
                request.getRole(),
                httpRequest.getRemoteAddr()
            );
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(400).body(e.getMessage());
        } catch (SQLException e) {
            return ResponseEntity.status(500).body("Database error: " + e.getMessage());
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@AuthenticationPrincipal SessionPrincipal principal) {
        try {
            sessionService.revoke(principal.sessionId());
            return ResponseEntity.noContent().build();
        } catch (SQLException e) {
            return ResponseEntity.status(500).body("Database error: " + e.getMessage());
        }
    }
}
