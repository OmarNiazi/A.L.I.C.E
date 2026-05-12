package com.alice.api.db;

import com.alice.api.model.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;

@Repository
public class UserDAO {

    @Autowired
    private DataSource dataSource;

    public User login(String username, String passwordHash) throws SQLException {
        String sql = "{call dbo.sp_LoginUser(?, ?)}";
        try (Connection conn = dataSource.getConnection();
             CallableStatement cs = conn.prepareCall(sql)) {
            cs.setString(1, username);
            cs.setString(2, passwordHash);
            try (ResultSet rs = cs.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public boolean usernameExists(String username) throws SQLException {
        String sql = "SELECT 1 FROM dbo.Users WHERE username = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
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
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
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
            User.Role.valueOf(rs.getString("role")),
            User.AccountStatus.valueOf(getOptionalString(rs, "account_status", "ACTIVE"))
        );
    }

    private String getOptionalString(ResultSet rs, String column, String fallback) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            if (column.equalsIgnoreCase(md.getColumnLabel(i))) {
                String value = rs.getString(column);
                return value != null ? value : fallback;
            }
        }
        return fallback;
    }
}
