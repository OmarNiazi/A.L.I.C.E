package com.alice.api.model;

public class User {

    public enum Role { ADMIN, SENDER, COURIER, RECEIVER }
    public enum AccountStatus { ACTIVE, SUSPENDED }

    private String publicKey;
    private String username;
    private String friendlyName;
    private Role   role;
    private AccountStatus accountStatus;

    public User(String publicKey, String username, String friendlyName, Role role) {
        this(publicKey, username, friendlyName, role, AccountStatus.ACTIVE);
    }

    public User(String publicKey, String username, String friendlyName, Role role,
                AccountStatus accountStatus) {
        this.publicKey    = publicKey;
        this.username     = username;
        this.friendlyName = friendlyName;
        this.role         = role;
        this.accountStatus = accountStatus;
    }

    public String getPublicKey()    { return publicKey; }
    public String getUsername()     { return username; }
    public String getFriendlyName() { return friendlyName; }
    public Role   getRole()         { return role; }
    public AccountStatus getAccountStatus() { return accountStatus; }
}
