-- UC-12 migration for an existing Azure SQL database.
-- Safe to run once before deploying the UC-12 API endpoints.

IF COL_LENGTH('dbo.Users', 'account_status') IS NULL
BEGIN
    ALTER TABLE dbo.Users
    ADD account_status VARCHAR(20) NULL;
END;
GO

UPDATE dbo.Users
SET account_status = 'ACTIVE'
WHERE account_status IS NULL;
GO

IF NOT EXISTS (
    SELECT 1
    FROM sys.default_constraints
    WHERE name = 'df_users_account_status'
      AND parent_object_id = OBJECT_ID('dbo.Users')
)
BEGIN
    ALTER TABLE dbo.Users
    ADD CONSTRAINT df_users_account_status DEFAULT 'ACTIVE' FOR account_status;
END;
GO

ALTER TABLE dbo.Users
ALTER COLUMN account_status VARCHAR(20) NOT NULL;
GO

IF NOT EXISTS (
    SELECT 1
    FROM sys.check_constraints
    WHERE name = 'chk_account_status'
      AND parent_object_id = OBJECT_ID('dbo.Users')
)
BEGIN
    ALTER TABLE dbo.Users
    ADD CONSTRAINT chk_account_status
        CHECK (account_status IN ('ACTIVE', 'SUSPENDED'));
END;
GO

IF NOT EXISTS (
    SELECT 1
    FROM sys.indexes
    WHERE name = 'ix_users_status'
      AND object_id = OBJECT_ID('dbo.Users')
)
BEGIN
    CREATE INDEX ix_users_status ON dbo.Users(account_status);
END;
GO

ALTER PROCEDURE dbo.sp_LoginUser
    @username      NVARCHAR(50),
    @password_hash VARCHAR(255)
AS
BEGIN
    SET NOCOUNT ON;
    SELECT public_key, username, friendly_name, role, account_status
    FROM dbo.Users
    WHERE username = @username
      AND password_hash = @password_hash
      AND account_status = 'ACTIVE';
END;
GO

ALTER PROCEDURE dbo.sp_GetUser
    @public_key VARCHAR(200)
AS
BEGIN
    SET NOCOUNT ON;
    SELECT public_key, username, friendly_name, role, account_status
    FROM dbo.Users
    WHERE public_key = @public_key;
END;
GO

ALTER PROCEDURE dbo.sp_GetAllUsers
AS
BEGIN
    SET NOCOUNT ON;
    SELECT public_key, username, friendly_name, role, account_status, created_at
    FROM dbo.Users
    ORDER BY role, account_status, friendly_name;
END;
GO
