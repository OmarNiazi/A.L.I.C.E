package com.alice.api.dto;

public record UpdateUserStatusRequest(String targetPublicKey, String accountStatus) {}
