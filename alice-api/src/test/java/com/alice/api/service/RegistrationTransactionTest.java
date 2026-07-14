package com.alice.api.service;

import com.alice.api.db.AuthenticationSessionDAO;
import com.alice.api.db.UserDAO;
import com.alice.api.dto.RegisterResponse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class RegistrationTransactionTest {

    @Test
    void sessionInsertFailure_rollsBackUserInsertSoPrivateKeyIsNotLost() throws Exception {
        JdbcFixture jdbc = fixture();
        when(jdbc.sessionInsert.executeUpdate())
            .thenThrow(new SQLException("session insert failed"));
        AuthService service = transactionalService(jdbc.dataSource);

        SQLException error = assertThrows(SQLException.class, () ->
            service.registerAndIssueSession(
                "sender", "secret1", "Sender", "SENDER", "127.0.0.1"));

        assertEquals("session insert failed", error.getMessage());
        verify(jdbc.userInsert).executeUpdate();
        verify(jdbc.connection).rollback();
        verify(jdbc.connection, never()).commit();
        verify(jdbc.dataSource, times(1)).getConnection();
    }

    @Test
    void successfulRegistration_commitsUserAndSessionTogetherAndReturnsAllSecrets()
            throws Exception {
        JdbcFixture jdbc = fixture();
        when(jdbc.sessionInsert.executeUpdate()).thenReturn(1);
        AuthService service = transactionalService(jdbc.dataSource);

        RegisterResponse response = service.registerAndIssueSession(
            "sender", "secret1", "Sender", "SENDER", "127.0.0.1");

        assertNotNull(response.getPrivateKey());
        assertNotNull(response.getAccessToken());
        assertEquals("sender", response.getUser().getUsername());
        verify(jdbc.userInsert).executeUpdate();
        verify(jdbc.sessionInsert).executeUpdate();
        verify(jdbc.connection).commit();
        verify(jdbc.connection, never()).rollback();
        verify(jdbc.dataSource, times(1)).getConnection();
    }

    private AuthService transactionalService(DataSource dataSource) {
        UserDAO users = new UserDAO(dataSource);
        AuthenticationSessionDAO sessions = new AuthenticationSessionDAO(dataSource);
        AuthService target = new AuthService(users, new SessionService(sessions));
        DataSourceTransactionManager transactionManager =
            new DataSourceTransactionManager(dataSource);
        TransactionInterceptor interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transactionManager);
        interceptor.setTransactionAttributeSource(
            new AnnotationTransactionAttributeSource());
        ProxyFactory factory = new ProxyFactory(target);
        factory.addAdvice(interceptor);
        return (AuthService) factory.getProxy();
    }

    private JdbcFixture fixture() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement usernameExists = mock(PreparedStatement.class);
        PreparedStatement userInsert = mock(PreparedStatement.class);
        PreparedStatement sessionInsert = mock(PreparedStatement.class);
        ResultSet usernameResult = mock(ResultSet.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(usernameExists.executeQuery()).thenReturn(usernameResult);
        when(usernameResult.next()).thenReturn(false);
        when(userInsert.executeUpdate()).thenReturn(1);
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("SELECT 1 FROM dbo.Users")) return usernameExists;
            if (sql.contains("INSERT INTO dbo.Users")) return userInsert;
            if (sql.contains("INSERT INTO dbo.AuthenticationSession")) return sessionInsert;
            throw new SQLException("Unexpected SQL in test: " + sql);
        });
        return new JdbcFixture(
            dataSource, connection, userInsert, sessionInsert);
    }

    private record JdbcFixture(
        DataSource dataSource,
        Connection connection,
        PreparedStatement userInsert,
        PreparedStatement sessionInsert
    ) {}
}
