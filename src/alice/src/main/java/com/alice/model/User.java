package com.alice.model;

public class User {

    public enum Role { ADMIN, SENDER, COURIER, RECEIVER }

    private final String publicKey;
    private final String username;
    private final String friendlyName;
    private final Role role;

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

    @Override
    public String toString() { return friendlyName + " [" + role + "]"; }
}














