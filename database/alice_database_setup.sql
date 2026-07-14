-- ============================================================
-- A.L.I.C.E. — Central Database Setup
-- Run this in SSMS against your SQL Server instance.
-- Re-runnable: drops and recreates ALICE_Database from scratch.
-- ============================================================

IF DB_ID('ALICE_Database') IS NOT NULL
BEGIN
    ALTER DATABASE ALICE_Database SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
    DROP DATABASE ALICE_Database;
END
GO

CREATE DATABASE ALICE_Database;
GO

USE ALICE_Database;
GO

-- ============================================================
-- LAYER 1: CHAIN MIRROR
-- Append-only. Mirrors the blockchain. Source of truth is
-- the blockchain; this layer is a read-optimised projection.
-- Rule: never UPDATE or DELETE from these tables (except
-- ShipmentAsset.current_* columns, which track latest state).
-- ============================================================

CREATE TABLE dbo.Block (
    block_height        INT             NOT NULL PRIMARY KEY,
    block_hash          CHAR(64)        NOT NULL UNIQUE,
    previous_hash       CHAR(64)        NOT NULL,
    merkle_root         CHAR(64)        NULL,
    block_timestamp     DATETIME2(3)    NOT NULL,
    nonce               BIGINT          NULL,
    miner_public_key    VARCHAR(200)    NULL,
    transaction_count   INT             NOT NULL DEFAULT 0,
    synced_at           DATETIME2(3)    NOT NULL DEFAULT SYSUTCDATETIME()
);
GO

CREATE INDEX ix_block_previoushash ON dbo.Block(previous_hash);
GO

CREATE TABLE dbo.ShipmentAsset (
    asset_id                        UNIQUEIDENTIFIER NOT NULL PRIMARY KEY,
    sender_public_key               VARCHAR(200)     NOT NULL,
    intended_receiver_public_key    VARCHAR(200)     NOT NULL,
    metadata_json                   NVARCHAR(MAX)    NULL,
    current_holder_public_key       VARCHAR(200)     NOT NULL,
    current_status                  VARCHAR(20)      NOT NULL DEFAULT 'CREATED',
    is_damaged                      BIT              NOT NULL DEFAULT 0,
    genesis_timestamp               DATETIME2(3)     NOT NULL,
    last_updated                    DATETIME2(3)     NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT chk_asset_status CHECK (
        current_status IN ('CREATED', 'IN_TRANSIT', 'DELIVERED', 'DAMAGED', 'DELIVERED_DAMAGED')
    )
);
GO

CREATE INDEX ix_asset_holder   ON dbo.ShipmentAsset(current_holder_public_key);
CREATE INDEX ix_asset_status   ON dbo.ShipmentAsset(current_status);
CREATE INDEX ix_asset_sender   ON dbo.ShipmentAsset(sender_public_key);
CREATE INDEX ix_asset_receiver ON dbo.ShipmentAsset(intended_receiver_public_key);
GO

CREATE TABLE dbo.LedgerTransaction (
    tx_id               BIGINT              IDENTITY(1,1) NOT NULL PRIMARY KEY,
    tx_hash             CHAR(64)            NOT NULL UNIQUE,
    block_height        INT                 NOT NULL,
    sequence_in_block   INT                 NOT NULL,
    asset_id            UNIQUEIDENTIFIER    NOT NULL,
    tx_type             VARCHAR(20)         NOT NULL,
    sender_public_key   VARCHAR(200)        NOT NULL,
    receiver_public_key VARCHAR(200)        NULL,
    signature           VARCHAR(512)        NOT NULL,
    tx_timestamp        DATETIME2(3)        NOT NULL,
    payload_json        NVARCHAR(MAX)       NULL,
    CONSTRAINT fk_tx_block    FOREIGN KEY (block_height) REFERENCES dbo.Block(block_height),
    CONSTRAINT fk_tx_asset    FOREIGN KEY (asset_id)     REFERENCES dbo.ShipmentAsset(asset_id),
    CONSTRAINT chk_tx_type    CHECK (tx_type IN ('GENESIS', 'CUSTODY_TRANSFER', 'DELIVERY', 'DAMAGE_FLAG')),
    CONSTRAINT uq_tx_blockseq UNIQUE (block_height, sequence_in_block)
);
GO

CREATE INDEX ix_tx_trail    ON dbo.LedgerTransaction(asset_id, block_height, sequence_in_block);
CREATE INDEX ix_tx_sender   ON dbo.LedgerTransaction(sender_public_key);
CREATE INDEX ix_tx_receiver ON dbo.LedgerTransaction(receiver_public_key);
CREATE INDEX ix_tx_type     ON dbo.LedgerTransaction(tx_type);
GO

CREATE TABLE dbo.CustodyRecord (
    custody_id          BIGINT              IDENTITY(1,1) NOT NULL PRIMARY KEY,
    tx_id               BIGINT              NOT NULL UNIQUE,
    asset_id            UNIQUEIDENTIFIER    NOT NULL,
    from_public_key     VARCHAR(200)        NOT NULL,
    to_public_key       VARCHAR(200)        NOT NULL,
    transfer_timestamp  DATETIME2(3)        NOT NULL,
    signature           VARCHAR(512)        NOT NULL,
    CONSTRAINT fk_custody_tx    FOREIGN KEY (tx_id)    REFERENCES dbo.LedgerTransaction(tx_id),
    CONSTRAINT fk_custody_asset FOREIGN KEY (asset_id) REFERENCES dbo.ShipmentAsset(asset_id)
);
GO

CREATE INDEX ix_custody_asset ON dbo.CustodyRecord(asset_id, transfer_timestamp);
GO

CREATE TABLE dbo.DamageAssessment (
    damage_id               BIGINT              IDENTITY(1,1) NOT NULL PRIMARY KEY,
    tx_id                   BIGINT              NOT NULL UNIQUE,
    asset_id                UNIQUEIDENTIFIER    NOT NULL,
    reported_by_public_key  VARCHAR(200)        NOT NULL,
    damage_description      NVARCHAR(500)       NOT NULL,
    reported_at             DATETIME2(3)        NOT NULL,
    CONSTRAINT fk_damage_tx    FOREIGN KEY (tx_id)    REFERENCES dbo.LedgerTransaction(tx_id),
    CONSTRAINT fk_damage_asset FOREIGN KEY (asset_id) REFERENCES dbo.ShipmentAsset(asset_id)
);
GO

CREATE INDEX ix_damage_asset ON dbo.DamageAssessment(asset_id);
GO

CREATE TABLE dbo.DeliveryReceipt (
    receipt_id          BIGINT              IDENTITY(1,1) NOT NULL PRIMARY KEY,
    tx_id               BIGINT              NOT NULL UNIQUE,
    asset_id            UNIQUEIDENTIFIER    NOT NULL UNIQUE,
    receiver_public_key VARCHAR(200)        NOT NULL,
    delivery_status     VARCHAR(20)         NOT NULL,
    final_signature     VARCHAR(512)        NOT NULL,
    delivered_at        DATETIME2(3)        NOT NULL,
    CONSTRAINT fk_receipt_tx    FOREIGN KEY (tx_id)    REFERENCES dbo.LedgerTransaction(tx_id),
    CONSTRAINT fk_receipt_asset FOREIGN KEY (asset_id) REFERENCES dbo.ShipmentAsset(asset_id),
    CONSTRAINT chk_receipt_status CHECK (delivery_status IN ('DELIVERED', 'DELIVERED_DAMAGED'))
);
GO

-- ============================================================
-- LAYER 2: USERS & IDENTITY
-- Central, multi-user. All registered system participants
-- live here. This is the authoritative identity registry.
-- ============================================================

CREATE TABLE dbo.Users (
    public_key      VARCHAR(200)    NOT NULL PRIMARY KEY,
    username        NVARCHAR(50)    NOT NULL UNIQUE,
    password_hash   VARCHAR(255)    NOT NULL,
    friendly_name   NVARCHAR(100)   NOT NULL,
    role            VARCHAR(20)     NOT NULL,
    account_status  VARCHAR(20)     NOT NULL DEFAULT 'ACTIVE',
    created_at      DATETIME2(3)    NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT chk_role CHECK (role IN ('ADMIN', 'SENDER', 'COURIER', 'RECEIVER')),
    CONSTRAINT chk_account_status CHECK (account_status IN ('ACTIVE', 'SUSPENDED'))
);
GO

CREATE INDEX ix_users_role ON dbo.Users(role);
CREATE INDEX ix_users_status ON dbo.Users(account_status);
GO

-- Personal address book, scoped per user.
-- A user can assign a custom friendly name to any public key
-- (e.g. contacts not yet registered in the system).
CREATE TABLE dbo.IdentityAlias (
    alias_id            INT             IDENTITY(1,1) NOT NULL PRIMARY KEY,
    owner_pk            VARCHAR(200)    NOT NULL,
    friendly_name       NVARCHAR(100)   NOT NULL,
    mapped_public_key   VARCHAR(200)    NOT NULL,
    notes               NVARCHAR(500)   NULL,
    created_at          DATETIME2(3)    NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT fk_alias_owner    FOREIGN KEY (owner_pk) REFERENCES dbo.Users(public_key),
    CONSTRAINT uq_alias_per_user UNIQUE (owner_pk, mapped_public_key)
);
GO

CREATE INDEX ix_alias_owner ON dbo.IdentityAlias(owner_pk);
GO

-- ============================================================
-- LAYER 3: OPERATIONAL (audit logs — append-only)
-- ============================================================

CREATE TABLE dbo.AuthenticationSession (
    session_id  UNIQUEIDENTIFIER NOT NULL PRIMARY KEY DEFAULT NEWID(),
    public_key  VARCHAR(200)     NOT NULL,
    role        VARCHAR(20)      NOT NULL,
    token_hash  CHAR(64)         NULL,
    login_time  DATETIME2(3)     NOT NULL DEFAULT SYSUTCDATETIME(),
    expires_at  DATETIME2(3)     NULL,
    logout_time DATETIME2(3)     NULL,
    is_active   BIT              NOT NULL DEFAULT 1,
    ip_address  VARCHAR(45)      NULL,
    CONSTRAINT fk_session_user FOREIGN KEY (public_key) REFERENCES dbo.Users(public_key),
    CONSTRAINT chk_active_session_token CHECK (
        is_active = 0 OR (token_hash IS NOT NULL AND expires_at IS NOT NULL)
    )
);
GO

CREATE INDEX ix_session_pk ON dbo.AuthenticationSession(public_key);
CREATE UNIQUE INDEX uq_session_token_hash ON dbo.AuthenticationSession(token_hash)
    WHERE token_hash IS NOT NULL;
GO

CREATE TABLE dbo.IntegrityCheckLog (
    check_id                BIGINT          IDENTITY(1,1) NOT NULL PRIMARY KEY,
    performed_at            DATETIME2(3)    NOT NULL DEFAULT SYSUTCDATETIME(),
    performed_by_public_key VARCHAR(200)    NULL,
    blocks_checked          INT             NOT NULL,
    result                  VARCHAR(20)     NOT NULL,
    mismatched_block_height INT             NULL,
    notes                   NVARCHAR(500)   NULL,
    CONSTRAINT chk_integrity_result CHECK (result IN ('INTACT', 'TAMPERED', 'INCOMPLETE'))
);
GO

-- ============================================================
-- VIEWS
-- ============================================================

-- Current state of every asset with resolved friendly names.
-- Names pulled from Users (registered participants).
CREATE VIEW dbo.vw_AssetCurrentStatus AS
SELECT
    a.asset_id,
    a.current_status,
    a.is_damaged,
    a.current_holder_public_key,
    holder.friendly_name        AS holder_name,
    a.sender_public_key,
    sender.friendly_name        AS sender_name,
    a.intended_receiver_public_key,
    recv.friendly_name          AS receiver_name,
    a.metadata_json,
    a.genesis_timestamp,
    a.last_updated
FROM dbo.ShipmentAsset a
LEFT JOIN dbo.Users holder ON holder.public_key = a.current_holder_public_key
LEFT JOIN dbo.Users sender ON sender.public_key = a.sender_public_key
LEFT JOIN dbo.Users recv   ON recv.public_key   = a.intended_receiver_public_key;
GO

-- Full chronological transaction history per asset.
CREATE VIEW dbo.vw_AssetAuditTrail AS
SELECT
    t.asset_id,
    t.tx_id,
    t.block_height,
    t.sequence_in_block,
    t.tx_type,
    t.tx_timestamp,
    t.sender_public_key,
    sender.friendly_name    AS sender_name,
    t.receiver_public_key,
    recv.friendly_name      AS receiver_name,
    t.signature,
    t.tx_hash,
    b.block_hash,
    b.block_timestamp
FROM dbo.LedgerTransaction t
JOIN  dbo.Block b            ON b.block_height = t.block_height
LEFT JOIN dbo.Users sender   ON sender.public_key = t.sender_public_key
LEFT JOIN dbo.Users recv     ON recv.public_key   = t.receiver_public_key;
GO

-- ============================================================
-- STORED PROCEDURES
-- ============================================================

-- UC-09: get current status of one asset
CREATE PROCEDURE dbo.sp_GetAssetStatus
    @asset_id UNIQUEIDENTIFIER
AS
BEGIN
    SET NOCOUNT ON;
    SELECT * FROM dbo.vw_AssetCurrentStatus WHERE asset_id = @asset_id;
END;
GO

-- UC-10: full audit trail for one asset
CREATE PROCEDURE dbo.sp_GetAssetTrail
    @asset_id UNIQUEIDENTIFIER
AS
BEGIN
    SET NOCOUNT ON;
    SELECT * FROM dbo.vw_AssetAuditTrail
    WHERE asset_id = @asset_id
    ORDER BY block_height ASC, sequence_in_block ASC;
END;
GO

-- Dashboard: all assets currently held by a given user
CREATE PROCEDURE dbo.sp_GetMyAssets
    @public_key VARCHAR(200)
AS
BEGIN
    SET NOCOUNT ON;
    SELECT * FROM dbo.vw_AssetCurrentStatus
    WHERE current_holder_public_key = @public_key
    ORDER BY last_updated DESC;
END;
GO

-- UC-02: login by username + password hash
CREATE PROCEDURE dbo.sp_LoginUser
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

-- UC-02: load user by public key
CREATE PROCEDURE dbo.sp_GetUser
    @public_key VARCHAR(200)
AS
BEGIN
    SET NOCOUNT ON;
    SELECT public_key, username, friendly_name, role, account_status
    FROM dbo.Users
    WHERE public_key = @public_key;
END;
GO

-- Admin: full user list
CREATE PROCEDURE dbo.sp_GetAllUsers
AS
BEGIN
    SET NOCOUNT ON;
    SELECT public_key, username, friendly_name, role, account_status, created_at
    FROM dbo.Users
    ORDER BY role, account_status, friendly_name;
END;
GO

-- Admin Dashboard: aggregate summary counts
CREATE PROCEDURE dbo.sp_GetDashboardSummary
AS
BEGIN
    SET NOCOUNT ON;

    DECLARE @block_height INT = (SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block);
    DECLARE @blocks_today INT = (SELECT COUNT(*) FROM dbo.Block WHERE block_timestamp >= CAST(GETDATE() AS DATE));
    DECLARE @active_assets INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE current_status IN ('CREATED', 'IN_TRANSIT', 'DAMAGED'));
    DECLARE @in_transit INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE current_status = 'IN_TRANSIT');
    DECLARE @delivered INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE current_status IN ('DELIVERED', 'DELIVERED_DAMAGED'));
    DECLARE @total_users INT = (SELECT COUNT(*) FROM dbo.Users);
    DECLARE @admin_users INT = (SELECT COUNT(*) FROM dbo.Users WHERE role = 'ADMIN');

    SELECT
        @block_height AS block_height,
        @blocks_today AS blocks_today,
        @active_assets AS active_assets,
        @in_transit AS in_transit,
        @delivered AS delivered,
        @total_users AS total_users,
        @admin_users AS admin_users;

    -- Also return the latest integrity check in a separate result set
    SELECT TOP 1 result, performed_at, blocks_checked
    FROM dbo.IntegrityCheckLog
    ORDER BY performed_at DESC;
END;
GO

-- Admin Dashboard: global recent activity
CREATE PROCEDURE dbo.sp_GetGlobalActivity
    @top_n INT = 10
AS
BEGIN
    SET NOCOUNT ON;
    SELECT TOP (@top_n) *
    FROM dbo.vw_AssetAuditTrail
    ORDER BY block_height DESC, sequence_in_block DESC;
END;
GO

-- Admin Dashboard: last 7 blocks for chain tip
CREATE PROCEDURE dbo.sp_GetChainTip
AS
BEGIN
    SET NOCOUNT ON;
    SELECT TOP 7 block_height, block_hash, block_timestamp
    FROM dbo.Block
    ORDER BY block_height DESC;
END;
GO

-- Sender Dashboard: user-specific aggregates and shipments
CREATE PROCEDURE dbo.sp_GetSenderDashboard
    @public_key VARCHAR(200)
AS
BEGIN
    SET NOCOUNT ON;

    -- 1. Summary counts
    DECLARE @total_shipments INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE sender_public_key = @public_key);
    DECLARE @in_transit INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE sender_public_key = @public_key AND current_status = 'IN_TRANSIT');
    DECLARE @delivered INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE sender_public_key = @public_key AND current_status IN ('DELIVERED', 'DELIVERED_DAMAGED'));
    DECLARE @damage_reports INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE sender_public_key = @public_key AND is_damaged = 1);
    DECLARE @awaiting_courier INT = (SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE sender_public_key = @public_key AND current_status = 'CREATED');

    SELECT 
        @total_shipments AS total_shipments,
        @in_transit AS in_transit,
        @delivered AS delivered,
        @damage_reports AS damage_reports,
        @awaiting_courier AS awaiting_courier;

    -- 2. Active shipments table
    SELECT TOP 10 * 
    FROM dbo.vw_AssetCurrentStatus
    WHERE sender_public_key = @public_key
    ORDER BY last_updated DESC;

    -- 3. Wallet stats
    SELECT COUNT(*) AS signed_tx_count
    FROM dbo.LedgerTransaction
    WHERE sender_public_key = @public_key;
END;
GO
