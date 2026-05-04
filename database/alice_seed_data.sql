-- ============================================================
-- A.L.I.C.E. — Seed Data
-- Run AFTER alice_database_setup.sql.
-- Clears all data and loads a complete sample lifecycle:
-- Alice (Sender) → Bob (Courier) → Charlie (Receiver)
-- ============================================================

USE ALICE_Database;
GO

-- Clear in dependency order
DELETE FROM dbo.IntegrityCheckLog;
DELETE FROM dbo.AuthenticationSession;
DELETE FROM dbo.DeliveryReceipt;
DELETE FROM dbo.DamageAssessment;
DELETE FROM dbo.CustodyRecord;
DELETE FROM dbo.LedgerTransaction;
DELETE FROM dbo.ShipmentAsset;
DELETE FROM dbo.Block;
DELETE FROM dbo.IdentityAlias;
DELETE FROM dbo.Users;
GO

-- ============================================================
-- Users (registered participants)
-- ============================================================

-- Passwords: alice=Alice123!, bob=Bob123!, charlie=Charlie123!, omar=Admin123!
INSERT INTO dbo.Users (public_key, username, password_hash, friendly_name, role) VALUES
('04' + REPLICATE('a', 128), 'alice',   LOWER(CONVERT(VARCHAR(64), HASHBYTES('SHA2_256', 'Alice123!'),   2)), 'Alice',   'SENDER'),
('04' + REPLICATE('b', 128), 'bob',     LOWER(CONVERT(VARCHAR(64), HASHBYTES('SHA2_256', 'Bob123!'),     2)), 'Bob',     'COURIER'),
('04' + REPLICATE('c', 128), 'charlie', LOWER(CONVERT(VARCHAR(64), HASHBYTES('SHA2_256', 'Charlie123!'), 2)), 'Charlie', 'RECEIVER'),
('04' + REPLICATE('d', 128), 'omar',    LOWER(CONVERT(VARCHAR(64), HASHBYTES('SHA2_256', 'Admin123!'),   2)), 'Omar',    'ADMIN');
GO

-- ============================================================
-- Sample shipment lifecycle
-- Block 0: genesis (empty)
-- Block 1: Alice initiates shipment to Charlie
-- Block 2: Bob accepts custody from Alice
-- Block 3: Charlie confirms delivery
-- ============================================================

DECLARE @alice_pk   VARCHAR(130) = '04' + REPLICATE('a', 128);
DECLARE @bob_pk     VARCHAR(130) = '04' + REPLICATE('b', 128);
DECLARE @charlie_pk VARCHAR(130) = '04' + REPLICATE('c', 128);

DECLARE @asset_id UNIQUEIDENTIFIER = 'aaaaaaaa-bbbb-cccc-dddd-111111111111';

DECLARE @hash0 CHAR(64) = REPLICATE('0', 64);
DECLARE @hash1 CHAR(64) = '1aaa' + REPLICATE('1a', 30);
DECLARE @hash2 CHAR(64) = '2bbb' + REPLICATE('2b', 30);
DECLARE @hash3 CHAR(64) = '3ccc' + REPLICATE('3c', 30);

DECLARE @tx_genesis_hash  CHAR(64) = 'ab01' + REPLICATE('ab', 30);
DECLARE @tx_custody_hash  CHAR(64) = 'ab02' + REPLICATE('ab', 30);
DECLARE @tx_delivery_hash CHAR(64) = 'ab03' + REPLICATE('ab', 30);

DECLARE @sig_a VARCHAR(512) = '3045022100' + REPLICATE('a', 60) + '02' + REPLICATE('a', 64);
DECLARE @sig_b VARCHAR(512) = '3045022100' + REPLICATE('b', 60) + '02' + REPLICATE('b', 64);
DECLARE @sig_c VARCHAR(512) = '3045022100' + REPLICATE('c', 60) + '02' + REPLICATE('c', 64);

DECLARE @t1 DATETIME2(3) = '2026-04-01 10:05:00.000';
DECLARE @t2 DATETIME2(3) = '2026-04-01 14:30:00.000';
DECLARE @t3 DATETIME2(3) = '2026-04-02 09:15:00.000';

-- Blocks
INSERT INTO dbo.Block (block_height, block_hash, previous_hash, block_timestamp, transaction_count) VALUES
(0, @hash0, @hash0, '2026-04-01 10:00:00.000', 0),
(1, @hash1, @hash0, @t1, 1),
(2, @hash2, @hash1, @t2, 1),
(3, @hash3, @hash2, @t3, 1);

-- Asset (final state: delivered to Charlie)
INSERT INTO dbo.ShipmentAsset (
    asset_id, sender_public_key, intended_receiver_public_key, metadata_json,
    current_holder_public_key, current_status, is_damaged, genesis_timestamp, last_updated
) VALUES (
    @asset_id, @alice_pk, @charlie_pk,
    '{"description":"Sample package","weight_kg":2.5,"dimensions_cm":"30x20x15","fragile":false}',
    @charlie_pk, 'DELIVERED', 0, @t1, @t3
);

-- Transactions
DECLARE @tx_id_genesis  BIGINT;
DECLARE @tx_id_custody  BIGINT;
DECLARE @tx_id_delivery BIGINT;

INSERT INTO dbo.LedgerTransaction
    (tx_hash, block_height, sequence_in_block, asset_id, tx_type, sender_public_key, receiver_public_key, signature, tx_timestamp, payload_json)
VALUES
    (@tx_genesis_hash,  1, 0, @asset_id, 'GENESIS',          @alice_pk, @charlie_pk, @sig_a, @t1, '{"action":"create"}'),
    (@tx_custody_hash,  2, 0, @asset_id, 'CUSTODY_TRANSFER',  @alice_pk, @bob_pk,     @sig_b, @t2, '{"action":"transfer","from":"Alice","to":"Bob"}'),
    (@tx_delivery_hash, 3, 0, @asset_id, 'DELIVERY',          @bob_pk,   @charlie_pk, @sig_c, @t3, '{"action":"deliver","status":"DELIVERED"}');

SET @tx_id_genesis  = (SELECT tx_id FROM dbo.LedgerTransaction WHERE tx_hash = @tx_genesis_hash);
SET @tx_id_custody  = (SELECT tx_id FROM dbo.LedgerTransaction WHERE tx_hash = @tx_custody_hash);
SET @tx_id_delivery = (SELECT tx_id FROM dbo.LedgerTransaction WHERE tx_hash = @tx_delivery_hash);

-- Detail rows
INSERT INTO dbo.CustodyRecord (tx_id, asset_id, from_public_key, to_public_key, transfer_timestamp, signature)
VALUES (@tx_id_custody, @asset_id, @alice_pk, @bob_pk, @t2, @sig_b);

INSERT INTO dbo.DeliveryReceipt (tx_id, asset_id, receiver_public_key, delivery_status, final_signature, delivered_at)
VALUES (@tx_id_delivery, @asset_id, @charlie_pk, 'DELIVERED', @sig_c, @t3);

-- Session log
INSERT INTO dbo.AuthenticationSession (public_key, role, login_time, logout_time, is_active, ip_address) VALUES
(@alice_pk, 'SENDER', '2026-04-01 09:55:00.000', '2026-04-01 10:30:00.000', 0, '197.0.0.1'),
(@alice_pk, 'SENDER', '2026-04-02 09:00:00.000', NULL,                       1, '197.0.0.1');

-- Integrity check log
INSERT INTO dbo.IntegrityCheckLog (performed_by_public_key, blocks_checked, result, notes)
VALUES (@alice_pk, 4, 'INTACT', 'Post-sync verification — all hashes match.');
GO

-- Verify
SELECT * FROM dbo.vw_AssetCurrentStatus;
GO
