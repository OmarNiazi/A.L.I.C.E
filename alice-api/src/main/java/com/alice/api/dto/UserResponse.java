package com.alice.api.dto;

public class UserResponse {
    private String publicKey;
    private String username;
    private String friendlyName;
    private String role;
    private String accountStatus;

    public UserResponse() {}

    public UserResponse(String publicKey, String username, String friendlyName, String role) {
        this(publicKey, username, friendlyName, role, "ACTIVE");
    }

    public UserResponse(String publicKey, String username, String friendlyName, String role,
                        String accountStatus) {
        this.publicKey    = publicKey;
        this.username     = username;
        this.friendlyName = friendlyName;
        this.role         = role;
        this.accountStatus = accountStatus;
    }

    public String getPublicKey()    { return publicKey; }
    public String getUsername()     { return username; }
    public String getFriendlyName() { return friendlyName; }
    public String getRole()         { return role; }
    public String getAccountStatus() { return accountStatus; }

    public void setPublicKey(String publicKey)       { this.publicKey = publicKey; }
    public void setUsername(String username)         { this.username = username; }
    public void setFriendlyName(String friendlyName) { this.friendlyName = friendlyName; }
    public void setRole(String role)                 { this.role = role; }
    public void setAccountStatus(String accountStatus) { this.accountStatus = accountStatus; }
}
