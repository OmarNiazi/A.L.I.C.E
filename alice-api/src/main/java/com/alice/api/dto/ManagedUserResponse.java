package com.alice.api.dto;

public record ManagedUserResponse(
    String publicKey,
    String username,
    String friendlyName,
    String role,
    String accountStatus,
    long createdAt
) {}
