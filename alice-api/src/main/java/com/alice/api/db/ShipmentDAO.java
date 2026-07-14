package com.alice.api.db;

import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import com.alice.api.util.CryptoUtil;
import com.alice.api.util.RequestValidation;

@Repository
public class ShipmentDAO {
    private final DataSource dataSource;

    public ShipmentDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void insertShipment(String assetId, String senderPK, String receiverPK, String metadataJson, long timestamp, String signature, String payload) throws SQLException {
        RequestValidation.requireAssetId(assetId);
        RequestValidation.requirePublicKey("senderPK", senderPK);
        RequestValidation.requirePublicKey("receiverPK", receiverPK);
        RequestValidation.requireText("metadataJson", metadataJson, 1_000_000);
        RequestValidation.requireSignedPayload(timestamp, signature, payload);
        String canonicalPayload = "GENESIS|" + assetId + "|" + senderPK + "|" + receiverPK
            + "|" + CryptoUtil.sha256(metadataJson) + "|" + timestamp;
        CryptoUtil.validateSignedPayload(canonicalPayload, payload, signature, senderPK);
        String assetSql = "INSERT INTO dbo.ShipmentAsset (asset_id, sender_public_key, intended_receiver_public_key, metadata_json, current_holder_public_key, current_status, is_damaged, genesis_timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        String blockSql = "INSERT INTO dbo.Block (block_height, block_hash, previous_hash, merkle_root, block_timestamp, transaction_count) VALUES (?, ?, ?, ?, ?, ?)";
        String txSql = "INSERT INTO dbo.LedgerTransaction (tx_hash, block_height, sequence_in_block, asset_id, tx_type, sender_public_key, receiver_public_key, signature, tx_timestamp, payload_json) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                validateParticipants(conn, senderPK, receiverPK);

                try (PreparedStatement stmt = conn.prepareStatement(assetSql)) {
                    stmt.setString(1, assetId);
                    stmt.setString(2, senderPK);
                    stmt.setString(3, receiverPK);
                    stmt.setString(4, metadataJson);
                    stmt.setString(5, senderPK);
                    stmt.setString(6, "CREATED");
                    stmt.setBoolean(7, false);
                    stmt.setTimestamp(8, new Timestamp(timestamp));
                    stmt.executeUpdate();
                }

                int height = 0;
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block WITH (UPDLOCK, HOLDLOCK)")) {
                    if (rs.next()) height = rs.getInt(1) + 1;
                }

                String prevHash = "0".repeat(64);
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT TOP 1 block_hash FROM dbo.Block ORDER BY block_height DESC")) {
                    if (rs.next()) prevHash = rs.getString(1);
                }

                // tx_hash recomputed from client-supplied payload + signature.
                // payload itself is persisted in payload_json so UC-11 can recompute without
                // knowing the per-tx-type formatPayload formula on the API side.
                String txHash = CryptoUtil.sha256(payload + (signature != null ? signature : ""));
                String merkleRoot = CryptoUtil.sha256(txHash);
                long blockTimestamp = System.currentTimeMillis();
                String blockHash = CryptoUtil.sha256(height + prevHash + merkleRoot + blockTimestamp);

                try (PreparedStatement stmt = conn.prepareStatement(blockSql)) {
                    stmt.setInt(1, height);
                    stmt.setString(2, blockHash);
                    stmt.setString(3, prevHash);
                    stmt.setString(4, merkleRoot);
                    stmt.setTimestamp(5, new Timestamp(blockTimestamp));
                    stmt.setInt(6, 1);
                    stmt.executeUpdate();
                }

                try (PreparedStatement stmt = conn.prepareStatement(txSql)) {
                    stmt.setString(1, txHash);
                    stmt.setInt(2, height);
                    stmt.setInt(3, 1);
                    stmt.setString(4, assetId);
                    stmt.setString(5, "GENESIS");
                    stmt.setString(6, senderPK);
                    stmt.setString(7, receiverPK);
                    stmt.setString(8, signature);
                    stmt.setTimestamp(9, new Timestamp(timestamp));
                    stmt.setString(10, payload);
                    stmt.executeUpdate();
                }

                conn.commit();
            } catch (IllegalArgumentException | SecurityException e) {
                conn.rollback();
                throw e;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private void validateParticipants(Connection conn, String senderPK, String receiverPK)
            throws SQLException {
        Participant sender = loadParticipant(conn, senderPK);
        Participant receiver = loadParticipant(conn, receiverPK);
        validateParticipantRoles(
            senderPK,
            sender == null ? null : sender.role(),
            sender == null ? null : sender.status(),
            receiverPK,
            receiver == null ? null : receiver.role(),
            receiver == null ? null : receiver.status());
    }

    private Participant loadParticipant(Connection conn, String publicKey) throws SQLException {
        if (publicKey == null || publicKey.isBlank()) return null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role, account_status FROM dbo.Users WHERE public_key = ?")) {
            ps.setString(1, publicKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                    ? new Participant(rs.getString("role"), rs.getString("account_status"))
                    : null;
            }
        }
    }

    static void validateParticipantRoles(
            String senderPK, String senderRole, String senderStatus,
            String receiverPK, String receiverRole, String receiverStatus) {
        if (senderPK == null || senderPK.isBlank() || senderRole == null) {
            throw new SecurityException("Sender account is not recognised");
        }
        if (!"ACTIVE".equals(senderStatus)) {
            throw new SecurityException("An ACTIVE sender account is required");
        }
        if (!"SENDER".equals(senderRole) && !"ADMIN".equals(senderRole)) {
            throw new SecurityException("SENDER or ADMIN role required");
        }
        if (receiverPK == null || receiverPK.isBlank() || receiverRole == null) {
            throw new IllegalArgumentException("Receiver account is not recognised");
        }
        if (senderPK.equals(receiverPK)) {
            throw new IllegalArgumentException("Sender and receiver must be different users");
        }
        if (!"ACTIVE".equals(receiverStatus)
                || (!"RECEIVER".equals(receiverRole) && !"ADMIN".equals(receiverRole))) {
            throw new IllegalArgumentException("An ACTIVE RECEIVER or ADMIN account is required");
        }
    }

    private record Participant(String role, String status) {}
}
