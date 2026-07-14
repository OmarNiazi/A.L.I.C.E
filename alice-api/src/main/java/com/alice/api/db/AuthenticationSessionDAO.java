package com.alice.api.db;

import com.alice.api.security.SessionPrincipal;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Repository
public class AuthenticationSessionDAO {

    private final DataSource dataSource;

    public AuthenticationSessionDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void createSession(UUID sessionId, String publicKey, String role,
                              String tokenHash, Instant expiresAt, String ipAddress)
            throws SQLException {
        String sql = """
            INSERT INTO dbo.AuthenticationSession
                (session_id, public_key, role, login_time, logout_time, is_active,
                 ip_address, token_hash, expires_at)
            VALUES (?, ?, ?, SYSUTCDATETIME(), NULL, 1, ?, ?, ?)
            """;
        withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, sessionId);
                ps.setString(2, publicKey);
                ps.setString(3, role);
                ps.setString(4, ipAddress);
                ps.setString(5, tokenHash);
                ps.setTimestamp(6, Timestamp.from(expiresAt));
                ps.executeUpdate();
                return null;
            }
        });
    }

    /**
     * Resolves against the current Users row rather than trusting the role
     * snapshot stored for audit. Role changes and suspensions therefore take
     * effect on the next request.
     */
    public SessionPrincipal findActiveByTokenHash(String tokenHash) throws SQLException {
        String sql = """
            SELECT s.session_id,
                   u.public_key,
                   u.username,
                   u.friendly_name,
                   u.role,
                   s.expires_at
            FROM dbo.AuthenticationSession s
            JOIN dbo.Users u ON u.public_key = s.public_key
            WHERE s.token_hash = ?
              AND s.is_active = 1
              AND s.expires_at > SYSUTCDATETIME()
              AND u.account_status = 'ACTIVE'
            """;
        return withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, tokenHash);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    Timestamp expiresAt = rs.getTimestamp("expires_at");
                    return new SessionPrincipal(
                        rs.getObject("session_id", UUID.class),
                        rs.getString("public_key"),
                        rs.getString("username"),
                        rs.getString("friendly_name"),
                        rs.getString("role"),
                        expiresAt.toInstant().getEpochSecond()
                    );
                }
            }
        });
    }

    public boolean revokeSession(UUID sessionId) throws SQLException {
        String sql = """
            UPDATE dbo.AuthenticationSession
            SET is_active = 0,
                logout_time = SYSUTCDATETIME()
            WHERE session_id = ? AND is_active = 1
            """;
        return withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, sessionId);
                return ps.executeUpdate() == 1;
            }
        });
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
}
