package com.alice.api.dto;

public record UpdateUserRoleRequest(String targetPublicKey, String role) {}
