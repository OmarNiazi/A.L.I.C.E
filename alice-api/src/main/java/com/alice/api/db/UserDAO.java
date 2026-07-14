package com.alice.api.db;

import com.alice.api.model.User;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;

@Repository
public class UserDAO {

    private final DataSource dataSource;

    public UserDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Loads the active account and stored password hash for API authentication. */
    public LoginRecord findForLogin(String username) throws SQLException {
        String sql = """
            SELECT public_key, username, friendly_name, role, account_status, password_hash
            FROM dbo.Users
            WHERE username = ? AND account_status = 'ACTIVE'
            """;
        return withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new LoginRecord(mapRow(rs), rs.getString("password_hash"));
                    }
                }
            }
            return null;
        });
    }

    /** Atomically replaces the legacy hash only if no concurrent login changed it. */
    public boolean upgradePasswordHash(String publicKey, String expectedLegacyHash,
                                       String bcryptHash) throws SQLException {
        String sql = """
            UPDATE dbo.Users
            SET password_hash = ?
            WHERE public_key = ? AND password_hash = ?
            """;
        return withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, bcryptHash);
                ps.setString(2, publicKey);
                ps.setString(3, expectedLegacyHash);
                return ps.executeUpdate() == 1;
            }
        });
    }

    public boolean usernameExists(String username) throws SQLException {
        String sql = "SELECT 1 FROM dbo.Users WHERE username = ?";
        return withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    public void register(String publicKey, String username, String passwordHash,
                         String friendlyName, String role) throws SQLException {
        String sql = "INSERT INTO dbo.Users (public_key, username, password_hash, friendly_name, role) " +
                     "VALUES (?, ?, ?, ?, ?)";
        withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, publicKey);
                ps.setString(2, username);
                ps.setString(3, passwordHash);
                ps.setString(4, friendlyName);
                ps.setString(5, role);
                ps.executeUpdate();
                return null;
            }
        });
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

    /** Uses Spring's transaction-bound connection when called inside @Transactional. */
    private <T> T withConnection(SqlWork<T> work) throws SQLException {
        Connection connection;
        try {
            connection = DataSourceUtils.getConnection(dataSource);
        } catch (DataAccessException error) {
            throw new SQLException(error.getMessage(), error);
        }
        try {
            return work.execute(connection);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T execute(Connection connection) throws SQLException;
    }

    public record LoginRecord(User user, String passwordHash) {}
}
