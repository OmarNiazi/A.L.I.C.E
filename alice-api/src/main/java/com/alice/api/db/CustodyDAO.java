package com.alice.api.db;

import com.alice.api.dto.CustodyContextResponse;
import com.alice.api.util.CryptoUtil;
import com.alice.api.util.RequestValidation;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;

@Repository
public class CustodyDAO {

    private final DataSource dataSource;

    public CustodyDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Narrow pre-transfer lookup for couriers and administrators. A courier is not
     * yet a shipment party while an asset is CREATED, so UC-09's party-restricted
     * status endpoint cannot safely serve this workflow.
     */
    public CustodyContextResponse getCustodyContext(String assetId, String callerPK)
            throws SQLException {
        RequestValidation.requireAssetId(assetId);
        RequestValidation.requirePublicKey("callerPK", callerPK);
        String sql = """
            SELECT CONVERT(varchar(36), sa.asset_id) AS asset_id,
                   sa.current_status,
                   sa.current_holder_public_key,
                   COALESCE(holder.friendly_name, holder.username,
                            LEFT(sa.current_holder_public_key, 12)) AS holder_name,
                   COALESCE(sender.friendly_name, sender.username,
                            LEFT(sa.sender_public_key, 12)) AS sender_name,
                   COALESCE(receiver.friendly_name, receiver.username,
                            LEFT(sa.intended_receiver_public_key, 12)) AS receiver_name
            FROM dbo.ShipmentAsset sa
            LEFT JOIN dbo.Users holder ON holder.public_key = sa.current_holder_public_key
            LEFT JOIN dbo.Users sender ON sender.public_key = sa.sender_public_key
            LEFT JOIN dbo.Users receiver ON receiver.public_key = sa.intended_receiver_public_key
            WHERE sa.asset_id = ?
            """;

        try (Connection conn = dataSource.getConnection()) {
            checkCustodyLookupAccess(conn, callerPK);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, assetId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    String status = rs.getString("current_status");
                    if (!"CREATED".equals(status) && !"IN_TRANSIT".equals(status)) {
                        throw new IllegalStateException(
                            "Cannot accept custody from status " + status);
                    }
                    return new CustodyContextResponse(
                        rs.getString("asset_id"),
                        status,
                        rs.getString("current_holder_public_key"),
                        rs.getString("holder_name"),
                        rs.getString("sender_name"),
                        rs.getString("receiver_name")
                    );
                }
            }
        }
    }

    private void checkCustodyLookupAccess(Connection conn, String callerPK) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role, account_status FROM dbo.Users WHERE public_key = ?")) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SecurityException("Caller not recognised");
                String role = rs.getString("role");
                String accountStatus = rs.getString("account_status");
                if (!"ACTIVE".equals(accountStatus)) {
                    throw new SecurityException("ACTIVE account required");
                }
                if (!"COURIER".equals(role) && !"ADMIN".equals(role)) {
                    throw new SecurityException("COURIER or ADMIN role required");
                }
            }
        }
    }

    public String acceptCustody(String assetId, String fromPK, String toPK,
                                long timestamp, String signature, String payload) throws SQLException {
        RequestValidation.requireAssetId(assetId);
        RequestValidation.requirePublicKey("fromPK", fromPK);
        RequestValidation.requirePublicKey("toPK", toPK);
        RequestValidation.requireSignedPayload(timestamp, signature, payload);
        validateTransferParties(fromPK, toPK);
        String canonicalPayload = "CUSTODY_TRANSFER|" + assetId + "|" + fromPK
            + "|" + toPK + "|" + timestamp;
        CryptoUtil.validateSignedPayload(canonicalPayload, payload, signature, toPK);
        String selectSql  = "SELECT current_status, current_holder_public_key " +
                            "FROM dbo.ShipmentAsset WITH (UPDLOCK, HOLDLOCK) WHERE asset_id = ?";
        String updateSql  = "UPDATE dbo.ShipmentAsset " +
                            "SET current_holder_public_key = ?, current_status = 'IN_TRANSIT', " +
                            "last_updated = SYSUTCDATETIME() WHERE asset_id = ?";
        String blockSql   = "INSERT INTO dbo.Block " +
                            "(block_height, block_hash, previous_hash, merkle_root, block_timestamp, transaction_count) " +
                            "VALUES (?, ?, ?, ?, ?, ?)";
        String txSql      = "INSERT INTO dbo.LedgerTransaction " +
                            "(tx_hash, block_height, sequence_in_block, asset_id, tx_type, " +
                            "sender_public_key, receiver_public_key, signature, tx_timestamp, payload_json) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        String custodySql = "INSERT INTO dbo.CustodyRecord " +
                            "(tx_id, asset_id, from_public_key, to_public_key, transfer_timestamp, signature) " +
                            "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. The accepting wallet must still belong to an active courier/admin.
                // The desktop role check is only a convenience; the API owns this rule.
                checkCustodyLookupAccess(conn, toPK);

                // 2. State guard — UPDLOCK + HOLDLOCK holds U-lock until commit (R5 concurrency safety)
                try (PreparedStatement stmt = conn.prepareStatement(selectSql)) {
                    stmt.setString(1, assetId);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Asset not found: " + assetId);
                        }
                        String status = rs.getString("current_status");
                        String holder = rs.getString("current_holder_public_key");
                        if (!status.equals("CREATED") && !status.equals("IN_TRANSIT")) {
                            throw new IllegalStateException("Cannot accept custody from status " + status);
                        }
                        if (!holder.equals(fromPK)) {
                            throw new IllegalStateException("Caller is not current holder");
                        }
                    }
                }

                // 3. Update ShipmentAsset — transfer custody
                try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
                    stmt.setString(1, toPK);
                    stmt.setString(2, assetId);
                    stmt.executeUpdate();
                }

                // 4. Next block height
                int height = 0;
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery(
                         "SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block WITH (UPDLOCK, HOLDLOCK)")) {
                    if (rs.next()) height = rs.getInt(1) + 1;
                }

                // 5. Previous block hash
                String prevHash = "0".repeat(64);
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery(
                         "SELECT TOP 1 block_hash FROM dbo.Block ORDER BY block_height DESC")) {
                    if (rs.next()) prevHash = rs.getString(1);
                }

                // 6. Compute hashes — tx_hash uses client-supplied payload (R2: never recompute server-side)
                String txHash       = CryptoUtil.sha256(payload + (signature != null ? signature : ""));
                String merkleRoot   = CryptoUtil.sha256(txHash);
                long blockTimestamp = System.currentTimeMillis();
                String blockHash    = CryptoUtil.sha256(height + prevHash + merkleRoot + blockTimestamp);

                // 7. Insert Block
                try (PreparedStatement stmt = conn.prepareStatement(blockSql)) {
                    stmt.setInt(1, height);
                    stmt.setString(2, blockHash);
                    stmt.setString(3, prevHash);
                    stmt.setString(4, merkleRoot);
                    stmt.setTimestamp(5, new Timestamp(blockTimestamp));
                    stmt.setInt(6, 1);
                    stmt.executeUpdate();
                }

                // 8. Insert LedgerTransaction — retrieve generated tx_id for CustodyRecord FK
                long txId;
                try (PreparedStatement stmt = conn.prepareStatement(txSql, Statement.RETURN_GENERATED_KEYS)) {
                    stmt.setString(1, txHash);
                    stmt.setInt(2, height);
                    stmt.setInt(3, 1);
                    stmt.setString(4, assetId);
                    stmt.setString(5, "CUSTODY_TRANSFER");
                    stmt.setString(6, fromPK);
                    stmt.setString(7, toPK);
                    stmt.setString(8, signature);
                    stmt.setTimestamp(9, new Timestamp(timestamp));
                    stmt.setString(10, payload);
                    stmt.executeUpdate();
                    try (ResultSet keys = stmt.getGeneratedKeys()) {
                        keys.next();
                        txId = keys.getLong(1);
                    }
                }

                // 9. Insert CustodyRecord (FK: tx_id -> LedgerTransaction, asset_id -> ShipmentAsset)
                try (PreparedStatement stmt = conn.prepareStatement(custodySql)) {
                    stmt.setLong(1, txId);
                    stmt.setString(2, assetId);
                    stmt.setString(3, fromPK);
                    stmt.setString(4, toPK);
                    stmt.setTimestamp(5, new Timestamp(timestamp));
                    stmt.setString(6, signature);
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

    static void validateTransferParties(String fromPK, String toPK) {
        if (fromPK == null || fromPK.isBlank() || toPK == null || toPK.isBlank()) {
            throw new IllegalArgumentException("Both custody parties are required");
        }
        if (fromPK.equals(toPK)) {
            throw new IllegalStateException("The current holder cannot transfer custody to itself");
        }
    }
}
