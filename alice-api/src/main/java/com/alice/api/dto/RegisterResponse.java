package com.alice.api.dto;

public class RegisterResponse {
    private UserResponse user;
    private String privateKey;

    public RegisterResponse(UserResponse user, String privateKey) {
        this.user       = user;
        this.privateKey = privateKey;
    }

    public UserResponse getUser()       { return user; }
    public String getPrivateKey()       { return privateKey; }
    public void setUser(UserResponse u) { this.user = u; }
    public void setPrivateKey(String k) { this.privateKey = k; }
}
