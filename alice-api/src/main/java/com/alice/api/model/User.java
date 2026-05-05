package com.alice.api.model;

public class User {

    public enum Role { ADMIN, SENDER, COURIER, RECEIVER }

    private String publicKey;
    private String username;
    private String friendlyName;
    private Role   role;

    public User(String publicKey, String username, String friendlyName, Role role) {
        this.publicKey    = publicKey;
        this.username     = username;
        this.friendlyName = friendlyName;
        this.role         = role;
    }

    public String getPublicKey()    { return publicKey; }
    public String getUsername()     { return username; }
    public String getFriendlyName() { return friendlyName; }
    public Role   getRole()         { return role; }
}
