package com.alice.api.dto;

public class RegisterRequest {
    private String username;
    private String password;
    private String friendlyName;
    private String role;

    public String getUsername()     { return username; }
    public String getPassword()     { return password; }
    public String getFriendlyName() { return friendlyName; }
    public String getRole()         { return role; }

    public void setUsername(String username)         { this.username = username; }
    public void setPassword(String password)         { this.password = password; }
    public void setFriendlyName(String friendlyName) { this.friendlyName = friendlyName; }
    public void setRole(String role)                 { this.role = role; }
}
