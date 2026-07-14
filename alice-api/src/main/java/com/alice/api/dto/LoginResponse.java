package com.alice.api.dto;

public record LoginResponse(
    UserResponse user,
    String accessToken,
    long expiresAt
) {}
