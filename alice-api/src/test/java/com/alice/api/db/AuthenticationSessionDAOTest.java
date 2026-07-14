package com.alice.api.db;

import com.alice.api.security.SessionPrincipal;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class AuthenticationSessionDAOTest {

    @Test
    void createSession_persistsAuditSnapshotHashAndExpiry() throws Exception {
        JdbcMocks jdbc = jdbc();
        AuthenticationSessionDAO dao = new AuthenticationSessionDAO(jdbc.dataSource);
        UUID id = UUID.randomUUID();
        Instant expiry = Instant.parse("2026-07-15T12:00:00Z");

        dao.createSession(id, "public-key", "SENDER", "sha256-token", expiry, "127.0.0.1");

        verify(jdbc.statement).setObject(1, id);
        verify(jdbc.statement).setString(2, "public-key");
        verify(jdbc.statement).setString(3, "SENDER");
        verify(jdbc.statement).setString(4, "127.0.0.1");
        verify(jdbc.statement).setString(5, "sha256-token");
        verify(jdbc.statement).setTimestamp(6, Timestamp.from(expiry));
        verify(jdbc.statement).executeUpdate();
    }

    @Test
    void findActiveSession_joinsCurrentActiveUserAndMapsCurrentRole() throws Exception {
        JdbcMocks jdbc = jdbc();
        AuthenticationSessionDAO dao = new AuthenticationSessionDAO(jdbc.dataSource);
        UUID id = UUID.randomUUID();
        Instant expiry = Instant.parse("2026-07-15T12:00:00Z");
        when(jdbc.statement.executeQuery()).thenReturn(jdbc.resultSet);
        when(jdbc.resultSet.next()).thenReturn(true);
        when(jdbc.resultSet.getObject("session_id", UUID.class)).thenReturn(id);
        when(jdbc.resultSet.getString("public_key")).thenReturn("public-key");
        when(jdbc.resultSet.getString("username")).thenReturn("sender");
        when(jdbc.resultSet.getString("friendly_name")).thenReturn("Sender");
        when(jdbc.resultSet.getString("role")).thenReturn("ADMIN");
        when(jdbc.resultSet.getTimestamp("expires_at")).thenReturn(Timestamp.from(expiry));

        SessionPrincipal result = dao.findActiveByTokenHash("sha256-token");

        assertNotNull(result);
        assertEquals(id, result.sessionId());
        assertEquals("ADMIN", result.role());
        assertEquals(expiry.getEpochSecond(), result.expiresAt());
        verify(jdbc.statement).setString(1, "sha256-token");
        assertTrue(jdbc.sql.getValue().contains("JOIN dbo.Users"));
        assertTrue(jdbc.sql.getValue().contains("u.account_status = 'ACTIVE'"));
        assertTrue(jdbc.sql.getValue().contains("s.expires_at > SYSUTCDATETIME()"));
    }

    @Test
    void findActiveSession_missingOrExpiredRowReturnsNull() throws Exception {
        JdbcMocks jdbc = jdbc();
        AuthenticationSessionDAO dao = new AuthenticationSessionDAO(jdbc.dataSource);
        when(jdbc.statement.executeQuery()).thenReturn(jdbc.resultSet);
        when(jdbc.resultSet.next()).thenReturn(false);

        assertNull(dao.findActiveByTokenHash("unknown-hash"));
    }

    @Test
    void revokeSession_onlyTransitionsAnActiveMatchingSession() throws Exception {
        JdbcMocks jdbc = jdbc();
        AuthenticationSessionDAO dao = new AuthenticationSessionDAO(jdbc.dataSource);
        UUID id = UUID.randomUUID();
        when(jdbc.statement.executeUpdate()).thenReturn(1);

        assertTrue(dao.revokeSession(id));

        verify(jdbc.statement).setObject(1, id);
        assertTrue(jdbc.sql.getValue().contains("WHERE session_id = ? AND is_active = 1"));
    }

    private JdbcMocks jdbc() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(sql.capture())).thenReturn(statement);
        return new JdbcMocks(dataSource, statement, resultSet, sql);
    }

    private record JdbcMocks(
        DataSource dataSource,
        PreparedStatement statement,
        ResultSet resultSet,
        ArgumentCaptor<String> sql
    ) {}
}
