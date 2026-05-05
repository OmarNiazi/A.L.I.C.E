package com.alice.api.controller;

import com.alice.api.dto.LoginRequest;
import com.alice.api.dto.RegisterRequest;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    // POST /api/auth/login
    // Body: { "username": "omar", "password": "Admin123!" }
    // 200 UserResponse | 401 invalid credentials | 500 DB error
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        try {
            UserResponse user = authService.login(request.getUsername(), request.getPassword());
            if (user == null) {
                return ResponseEntity.status(401).body("Invalid username or password.");
            }
            return ResponseEntity.ok(user);
        } catch (SQLException e) {
            return ResponseEntity.status(500).body("Database error: " + e.getMessage());
        }
    }

    // POST /api/auth/register
    // Body: { "username": "...", "password": "...", "friendlyName": "...", "role": "SENDER" }
    // 200 RegisterResponse (includes privateKey) | 400 username taken | 500 DB error
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
        try {
            RegisterResponse response = authService.register(
                request.getUsername(),
                request.getPassword(),
                request.getFriendlyName(),
                request.getRole()
            );
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(400).body(e.getMessage());
        } catch (SQLException e) {
            return ResponseEntity.status(500).body("Database error: " + e.getMessage());
        }
    }
}
