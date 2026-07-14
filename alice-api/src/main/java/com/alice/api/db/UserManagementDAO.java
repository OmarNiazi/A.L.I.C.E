package com.alice.api.db;

import com.alice.api.dto.ManagedUserResponse;
import com.alice.api.model.User;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class UserManagementDAO {

    private final DataSource dataSource;

    public UserManagementDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<ManagedUserResponse> listUsers(String callerPK) throws SQLException {
        List<ManagedUserResponse> users = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            checkAdmin(conn, callerPK);
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetAllUsers}")) {
                try (ResultSet rs = cs.executeQuery()) {
                    while (rs.next()) {
                        Timestamp createdAt = rs.getTimestamp("created_at");
                        users.add(new ManagedUserResponse(
                            rs.getString("public_key"),
                            rs.getString("username"),
                            rs.getString("friendly_name"),
                            rs.getString("role"),
                            rs.getString("account_status"),
                            createdAt != null ? createdAt.getTime() : 0L
                        ));
                    }
                }
            }
        }
        return users;
    }

    /**
     * Directory listing for all authenticated users (not just admins).
     * Used for public key lookup in transaction dialogs.
     */
    public List<ManagedUserResponse> listUsersDirectory(String callerPK) throws SQLException {
        List<ManagedUserResponse> users = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            // Only check that caller exists - any authenticated user can view directory
            checkCallerExists(conn, callerPK);
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetAllUsers}")) {
                try (ResultSet rs = cs.executeQuery()) {
                    while (rs.next()) {
                        Timestamp createdAt = rs.getTimestamp("created_at");
                        users.add(new ManagedUserResponse(
                            rs.getString("public_key"),
                            rs.getString("username"),
                            rs.getString("friendly_name"),
                            rs.getString("role"),
                            rs.getString("account_status"),
                            createdAt != null ? createdAt.getTime() : 0L
                        ));
                    }
                }
            }
        }
        return users;
    }

    public boolean updateRole(String callerPK, String targetPublicKey, User.Role role) throws SQLException {
        validateDifferentTarget(callerPK, targetPublicKey);
        try (Connection conn = dataSource.getConnection()) {
            checkAdmin(conn, callerPK);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE dbo.Users SET role = ? WHERE public_key = ?")) {
                ps.setString(1, role.name());
                ps.setString(2, targetPublicKey);
                return ps.executeUpdate() == 1;
            }
        }
    }

    public boolean updateStatus(String callerPK, String targetPublicKey,
                                User.AccountStatus accountStatus) throws SQLException {
        validateDifferentTarget(callerPK, targetPublicKey);
        try (Connection conn = dataSource.getConnection()) {
            checkAdmin(conn, callerPK);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE dbo.Users SET account_status = ? WHERE public_key = ?")) {
                ps.setString(1, accountStatus.name());
                ps.setString(2, targetPublicKey);
                return ps.executeUpdate() == 1;
            }
        }
    }

    private void checkAdmin(Connection conn, String callerPK) throws SQLException {
        String role = null;
        String accountStatus = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role, account_status FROM dbo.Users WHERE public_key = ?")) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    role = rs.getString("role");
                    accountStatus = rs.getString("account_status");
                }
            }
        }
        validateAdminCaller(role, accountStatus);
    }

    static void validateAdminCaller(String role, String accountStatus) {
        if (role == null || accountStatus == null) {
            throw new SecurityException("Caller not recognised");
        }
        if (!"ACTIVE".equals(accountStatus)) {
            throw new SecurityException("ACTIVE account required");
        }
        if (!"ADMIN".equals(role)) {
            throw new SecurityException("ADMIN role required");
        }
    }

    private void checkCallerExists(Connection conn, String callerPK) throws SQLException {
        String accountStatus = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT account_status FROM dbo.Users WHERE public_key = ?")) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) accountStatus = rs.getString("account_status");
            }
        }
        validateDirectoryCaller(accountStatus);
    }

    static void validateDirectoryCaller(String accountStatus) {
        if (accountStatus == null) throw new SecurityException("Caller not recognised");
        if (!"ACTIVE".equals(accountStatus)) {
            throw new SecurityException("ACTIVE account required");
        }
    }

    static void validateDifferentTarget(String callerPK, String targetPublicKey) {
        if (callerPK == null || callerPK.isBlank()
                || targetPublicKey == null || targetPublicKey.isBlank()) {
            throw new IllegalArgumentException("Caller and target public keys are required");
        }
        if (callerPK.equals(targetPublicKey)) {
            throw new SecurityException(
                "Administrators cannot change their own role or account status");
        }
    }
}
