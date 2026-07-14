package com.alice.api.db;

import com.alice.api.util.CryptoUtil;
import com.alice.api.util.RequestValidation;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;

@Repository
public class DamageDAO {

    private final DataSource dataSource;

    public DamageDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public String reportDamage(String assetId, String reporterPK, String damageDescription,
                               long timestamp, String signature, String payload) throws SQLException {
        RequestValidation.requireAssetId(assetId);
        RequestValidation.requirePublicKey("reporterPK", reporterPK);
        RequestValidation.requireDamageDescription(damageDescription);
        RequestValidation.requireSignedPayload(timestamp, signature, payload);
        String canonicalPayload = "DAMAGE_FLAG|" + assetId + "|" + reporterPK
            + "|true|" + CryptoUtil.sha256(damageDescription) + "|" + timestamp;
        CryptoUtil.validateSignedPayload(canonicalPayload, payload, signature, reporterPK);
        String selectSql  = "SELECT current_status, current_holder_public_key, " +
                            "intended_receiver_public_key " +
                            "FROM dbo.ShipmentAsset WITH (UPDLOCK, HOLDLOCK) WHERE asset_id = ?";
        String updateSql  = "UPDATE dbo.ShipmentAsset " +
                            "SET current_status = ?, is_damaged = 1, " +
                            "last_updated = SYSUTCDATETIME() WHERE asset_id = ?";
        String blockSql   = "INSERT INTO dbo.Block " +
                            "(block_height, block_hash, previous_hash, merkle_root, block_timestamp, transaction_count) " +
                            "VALUES (?, ?, ?, ?, ?, ?)";
        String txSql      = "INSERT INTO dbo.LedgerTransaction " +
                            "(tx_hash, block_height, sequence_in_block, asset_id, tx_type, " +
                            "sender_public_key, receiver_public_key, signature, tx_timestamp, payload_json) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        String damageSql  = "INSERT INTO dbo.DamageAssessment " +
                            "(tx_id, asset_id, reported_by_public_key, damage_description, reported_at) " +
                            "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. A suspended/unknown account cannot mutate the ledger, even
                // when its public key is still recorded on the shipment.
                requireActiveActor(conn, reporterPK);

                // 2. State guard — UPDLOCK + HOLDLOCK holds until commit
                String currentStatus;
                try (PreparedStatement stmt = conn.prepareStatement(selectSql)) {
                    stmt.setString(1, assetId);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Asset not found: " + assetId);
                        }
                        currentStatus = rs.getString("current_status");
                        String holder = rs.getString("current_holder_public_key");
                        String intendedReceiver = rs.getString("intended_receiver_public_key");
                        validateReporter(currentStatus, holder, intendedReceiver, reporterPK);
                    }
                }

                // 3. Determine new status
                String newStatus = currentStatus.equals("IN_TRANSIT") ? "DAMAGED" : "DELIVERED_DAMAGED";

                // 4. Update ShipmentAsset
                try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
                    stmt.setString(1, newStatus);
                    stmt.setString(2, assetId);
                    stmt.executeUpdate();
                }

                // 5. Next block height
                int height = 0;
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery(
                         "SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block WITH (UPDLOCK, HOLDLOCK)")) {
                    if (rs.next()) height = rs.getInt(1) + 1;
                }

                // 6. Previous block hash
                String prevHash = "0".repeat(64);
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery(
                         "SELECT TOP 1 block_hash FROM dbo.Block ORDER BY block_height DESC")) {
                    if (rs.next()) prevHash = rs.getString(1);
                }

                // 7. Compute hashes — tx_hash uses client-supplied payload
                String txHash       = CryptoUtil.sha256(payload + (signature != null ? signature : ""));
                String merkleRoot   = CryptoUtil.sha256(txHash);
                long blockTimestamp = System.currentTimeMillis();
                String blockHash    = CryptoUtil.sha256(height + prevHash + merkleRoot + blockTimestamp);

                // 8. Insert Block
                try (PreparedStatement stmt = conn.prepareStatement(blockSql)) {
                    stmt.setInt(1, height);
                    stmt.setString(2, blockHash);
                    stmt.setString(3, prevHash);
                    stmt.setString(4, merkleRoot);
                    stmt.setTimestamp(5, new Timestamp(blockTimestamp));
                    stmt.setInt(6, 1);
                    stmt.executeUpdate();
                }

                // 9. Insert LedgerTransaction — retrieve generated tx_id for DamageAssessment FK
                long txId;
                try (PreparedStatement stmt = conn.prepareStatement(txSql, Statement.RETURN_GENERATED_KEYS)) {
                    stmt.setString(1, txHash);
                    stmt.setInt(2, height);
                    stmt.setInt(3, 1);
                    stmt.setString(4, assetId);
                    stmt.setString(5, "DAMAGE_FLAG");
                    stmt.setString(6, reporterPK);
                    stmt.setNull(7, Types.VARCHAR);
                    stmt.setString(8, signature);
                    stmt.setTimestamp(9, new Timestamp(timestamp));
                    stmt.setString(10, payload);
                    stmt.executeUpdate();
                    try (ResultSet keys = stmt.getGeneratedKeys()) {
                        keys.next();
                        txId = keys.getLong(1);
                    }
                }

                // 10. Insert DamageAssessment (FK: tx_id -> LedgerTransaction, asset_id -> ShipmentAsset)
                try (PreparedStatement stmt = conn.prepareStatement(damageSql)) {
                    stmt.setLong(1, txId);
                    stmt.setString(2, assetId);
                    stmt.setString(3, reporterPK);
                    stmt.setString(4, damageDescription);
                    stmt.setTimestamp(5, new Timestamp(timestamp));
                    stmt.executeUpdate();
                }

                conn.commit();
                return txHash;

            } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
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

    /**
     * A courier may flag damage while holding an in-transit package. The intended
     * receiver may also flag damage during receipt inspection, before recording
     * the final DELIVERY transaction. Once delivery is complete, only the current
     * holder may add a post-delivery assessment.
     */
    static void validateReporter(String currentStatus, String holderPK,
                                 String intendedReceiverPK, String reporterPK) {
        if (!"IN_TRANSIT".equals(currentStatus) && !"DELIVERED".equals(currentStatus)) {
            throw new IllegalStateException("Cannot report damage from status " + currentStatus);
        }

        boolean currentHolder = reporterPK != null && reporterPK.equals(holderPK);
        boolean receivingParty = "IN_TRANSIT".equals(currentStatus)
            && reporterPK != null && reporterPK.equals(intendedReceiverPK);
        if (!currentHolder && !receivingParty) {
            throw new SecurityException(
                "Caller is neither the current holder nor the intended receiver of this asset");
        }
    }

    private void requireActiveActor(Connection conn, String publicKey) throws SQLException {
        String accountStatus = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT account_status FROM dbo.Users WITH (UPDLOCK, HOLDLOCK) "
                    + "WHERE public_key = ?")) {
            ps.setString(1, publicKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) accountStatus = rs.getString("account_status");
            }
        }
        validateActiveActor(accountStatus);
    }

    static void validateActiveActor(String accountStatus) {
        if (accountStatus == null) throw new SecurityException("Reporter account not recognised");
        if (!"ACTIVE".equals(accountStatus)) {
            throw new SecurityException("ACTIVE account required");
        }
    }
}
