package com.alice.api.dto;

public class RegisterResponse {
    private UserResponse user;
    private String privateKey;
    private String accessToken;
    private long expiresAt;

    public RegisterResponse(UserResponse user, String privateKey) {
        this.user       = user;
        this.privateKey = privateKey;
    }

    public UserResponse getUser()       { return user; }
    public String getPrivateKey()       { return privateKey; }
    public String getAccessToken()      { return accessToken; }
    public long getExpiresAt()          { return expiresAt; }
    public void setUser(UserResponse u) { this.user = u; }
    public void setPrivateKey(String k) { this.privateKey = k; }
    public void setAccessToken(String accessToken) { this.accessToken = accessToken; }
    public void setExpiresAt(long expiresAt) { this.expiresAt = expiresAt; }
}
