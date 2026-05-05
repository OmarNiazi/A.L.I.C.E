package com.alice.api.db;

import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.UUID;
import com.alice.api.util.CryptoUtil;

@Repository
public class ShipmentDAO {
    private final DataSource dataSource;

    public ShipmentDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void insertShipment(String assetId, String senderPK, String receiverPK, String metadataJson, long timestamp, String signature) throws SQLException {
        String assetSql = "INSERT INTO dbo.ShipmentAsset (asset_id, sender_public_key, intended_receiver_public_key, metadata_json, current_holder_public_key, current_status, is_damaged, genesis_timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        String blockSql = "INSERT INTO dbo.Block (block_height, block_hash, previous_hash, merkle_root, block_timestamp, transaction_count) VALUES (?, ?, ?, ?, ?, ?)";
        String txSql = "INSERT INTO dbo.LedgerTransaction (tx_hash, block_height, sequence_in_block, asset_id, tx_type, sender_public_key, receiver_public_key, signature, tx_timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Insert Asset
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

                // 2. Get next block height
                int height = 0;
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block WITH (UPDLOCK, HOLDLOCK)")) {
                    if (rs.next()) height = rs.getInt(1) + 1;
                }

                // 3. Get previous hash
                String prevHash = "0".repeat(64);
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT TOP 1 block_hash FROM dbo.Block ORDER BY block_height DESC")) {
                    if (rs.next()) prevHash = rs.getString(1);
                }

                // 4. Compute correct hashes according to Blockchain constraints
                String metadataHash = CryptoUtil.sha256(metadataJson);
                String payload = "GENESIS|" + assetId + "|" + senderPK + "|" + receiverPK + "|" + metadataHash + "|" + timestamp;
                String txHash = CryptoUtil.sha256(payload + (signature != null ? signature : ""));
                String merkleRoot = CryptoUtil.sha256(txHash);
                long blockTimestamp = System.currentTimeMillis();
                String blockHash = CryptoUtil.sha256(height + prevHash + merkleRoot + blockTimestamp);

                // Block must exist before LedgerTransaction because fk_tx_block points to dbo.Block.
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
                    stmt.executeUpdate();
                }

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }
}
