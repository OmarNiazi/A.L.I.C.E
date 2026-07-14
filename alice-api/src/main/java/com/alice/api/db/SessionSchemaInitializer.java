package com.alice.api.db;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Applies the small, idempotent schema extension required by bearer sessions.
 *
 * <p>The project predates a migration framework and production deployments are
 * performed directly from {@code main}. Running this additive migration before
 * the web server accepts logins prevents a new API build from depending on a
 * manual Azure SQL step. The equivalent operator script remains in
 * {@code database/alice_bearer_sessions_migration_azure.sql}.</p>
 */
@Component
public class SessionSchemaInitializer implements ApplicationRunner {

    private final DataSource dataSource;

    public SessionSchemaInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                IF EXISTS (
                    SELECT 1 FROM sys.columns
                    WHERE object_id = OBJECT_ID('dbo.Users')
                      AND name = 'password_hash'
                      AND max_length < 255
                )
                    ALTER TABLE dbo.Users ALTER COLUMN password_hash VARCHAR(255) NOT NULL
                """);
            statement.execute("""
                IF COL_LENGTH('dbo.AuthenticationSession', 'token_hash') IS NULL
                    ALTER TABLE dbo.AuthenticationSession ADD token_hash CHAR(64) NULL
                """);
            statement.execute("""
                IF COL_LENGTH('dbo.AuthenticationSession', 'expires_at') IS NULL
                    ALTER TABLE dbo.AuthenticationSession ADD expires_at DATETIME2(3) NULL
                """);
            statement.executeUpdate("""
                UPDATE dbo.AuthenticationSession
                SET is_active = 0,
                    logout_time = COALESCE(logout_time, SYSUTCDATETIME())
                WHERE is_active = 1
                  AND (token_hash IS NULL OR expires_at IS NULL)
                """);
            statement.execute("""
                IF NOT EXISTS (
                    SELECT 1 FROM sys.indexes
                    WHERE object_id = OBJECT_ID('dbo.AuthenticationSession')
                      AND name = 'uq_session_token_hash'
                )
                    CREATE UNIQUE INDEX uq_session_token_hash
                        ON dbo.AuthenticationSession(token_hash)
                        WHERE token_hash IS NOT NULL
                """);
            statement.execute("""
                IF NOT EXISTS (
                    SELECT 1 FROM sys.check_constraints
                    WHERE parent_object_id = OBJECT_ID('dbo.AuthenticationSession')
                      AND name = 'chk_active_session_token'
                )
                    ALTER TABLE dbo.AuthenticationSession WITH CHECK
                    ADD CONSTRAINT chk_active_session_token CHECK (
                        is_active = 0 OR (token_hash IS NOT NULL AND expires_at IS NOT NULL)
                    )
                """);
        }
    }
}
