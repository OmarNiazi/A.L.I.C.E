package com.alice.db;

import com.alice.model.User;

import java.sql.*;

public class UserDAO {

    public User login(String username, String passwordHash) throws SQLException {
        String sql = "{call dbo.sp_LoginUser(?, ?)}";
        try (CallableStatement cs = DBConnection.get().prepareCall(sql)) {
            cs.setString(1, username);
            cs.setString(2, passwordHash);
            try (ResultSet rs = cs.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public boolean usernameExists(String username) throws SQLException {
        String sql = "SELECT 1 FROM dbo.Users WHERE username = ?";
        try (PreparedStatement ps = DBConnection.get().prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void register(String publicKey, String username, String passwordHash,
                         String friendlyName, String role) throws SQLException {
        String sql = "INSERT INTO dbo.Users (public_key, username, password_hash, friendly_name, role) " +
                     "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = DBConnection.get().prepareStatement(sql)) {
            ps.setString(1, publicKey);
            ps.setString(2, username);
            ps.setString(3, passwordHash);
            ps.setString(4, friendlyName);
            ps.setString(5, role);
            ps.executeUpdate();
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {
        return new User(
            rs.getString("public_key"),
            rs.getString("username"),
            rs.getString("friendly_name"),
            User.Role.valueOf(rs.getString("role"))
        );
    }
}














