-- ============================================================
-- A.L.I.C.E. — Server-issued bearer-session migration (Azure SQL)
-- Idempotent and non-destructive. Run before deploying the bearer-auth API.
-- ============================================================

IF EXISTS (
    SELECT 1 FROM sys.columns
    WHERE object_id = OBJECT_ID('dbo.Users')
      AND name = 'password_hash'
      AND max_length < 255
)
    ALTER TABLE dbo.Users ALTER COLUMN password_hash VARCHAR(255) NOT NULL;
GO

IF COL_LENGTH('dbo.AuthenticationSession', 'token_hash') IS NULL
    ALTER TABLE dbo.AuthenticationSession ADD token_hash CHAR(64) NULL;
GO

IF COL_LENGTH('dbo.AuthenticationSession', 'expires_at') IS NULL
    ALTER TABLE dbo.AuthenticationSession ADD expires_at DATETIME2(3) NULL;
GO

-- Legacy rows never possessed a bearer token and must not remain active.
UPDATE dbo.AuthenticationSession
SET is_active = 0,
    logout_time = COALESCE(logout_time, SYSUTCDATETIME())
WHERE is_active = 1
  AND (token_hash IS NULL OR expires_at IS NULL);
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.AuthenticationSession')
      AND name = 'uq_session_token_hash'
)
    CREATE UNIQUE INDEX uq_session_token_hash
        ON dbo.AuthenticationSession(token_hash)
        WHERE token_hash IS NOT NULL;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID('dbo.AuthenticationSession')
      AND name = 'chk_active_session_token'
)
    ALTER TABLE dbo.AuthenticationSession WITH CHECK
    ADD CONSTRAINT chk_active_session_token CHECK (
        is_active = 0 OR (token_hash IS NOT NULL AND expires_at IS NOT NULL)
    );
GO
