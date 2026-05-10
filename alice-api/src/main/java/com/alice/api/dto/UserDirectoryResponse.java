package com.alice.api.dto;

public class UserDirectoryResponse {
    private String publicKey;
    private String username;
    private String friendlyName;
    private String role;
    private long createdAt;
    private int txCount;

    public UserDirectoryResponse(String publicKey, String username, String friendlyName, String role, long createdAt, int txCount) {
        this.publicKey = publicKey;
        this.username = username;
        this.friendlyName = friendlyName;
        this.role = role;
        this.createdAt = createdAt;
        this.txCount = txCount;
    }

    // Getters
    public String getPublicKey() { return publicKey; }
    public String getUsername() { return username; }
    public String getFriendlyName() { return friendlyName; }
    public String getRole() { return role; }
    public long getCreatedAt() { return createdAt; }
    public int getTxCount() { return txCount; }
}
