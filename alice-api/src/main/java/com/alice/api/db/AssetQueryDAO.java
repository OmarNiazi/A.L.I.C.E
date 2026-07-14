package com.alice.api.db;

import com.alice.api.dto.AssetStatusResponse;
import com.alice.api.dto.AuditEntryResponse;
import com.alice.api.util.RequestValidation;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class AssetQueryDAO {

    private final DataSource dataSource;

    public AssetQueryDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public AssetStatusResponse getAssetStatus(String assetId, String callerPK) throws SQLException {
        RequestValidation.requireAssetId(assetId);
        RequestValidation.requirePublicKey("callerPK", callerPK);
        try (Connection conn = dataSource.getConnection()) {
            checkAccess(conn, assetId, callerPK);
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetAssetStatus(?)}")) {
                cs.setString(1, assetId);
                try (ResultSet rs = cs.executeQuery()) {
                    if (!rs.next()) return null;
                    return new AssetStatusResponse(
                        rs.getString("asset_id"),
                        rs.getString("current_status"),
                        rs.getBoolean("is_damaged"),
                        rs.getString("current_holder_public_key"),
                        rs.getString("holder_name"),
                        rs.getString("sender_public_key"),
                        rs.getString("sender_name"),
                        rs.getString("intended_receiver_public_key"),
                        rs.getString("receiver_name"),
                        rs.getString("metadata_json"),
                        rs.getTimestamp("genesis_timestamp").getTime(),
                        rs.getTimestamp("last_updated").getTime()
                    );
                }
            }
        }
    }

    public List<AuditEntryResponse> getAssetTrail(String assetId, String callerPK) throws SQLException {
        RequestValidation.requireAssetId(assetId);
        RequestValidation.requirePublicKey("callerPK", callerPK);
        List<AuditEntryResponse> entries = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            checkAccess(conn, assetId, callerPK);
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetAssetTrail(?)}")) {
                cs.setString(1, assetId);
                try (ResultSet rs = cs.executeQuery()) {
                    while (rs.next()) {
                        Timestamp txTs = rs.getTimestamp("tx_timestamp");
                        entries.add(new AuditEntryResponse(
                            rs.getString("asset_id"),
                            rs.getLong("tx_id"),
                            rs.getInt("block_height"),
                            rs.getInt("sequence_in_block"),
                            rs.getString("tx_type"),
                            txTs != null ? txTs.getTime() : 0L,
                            rs.getString("sender_public_key"),
                            rs.getString("sender_name"),
                            rs.getString("receiver_public_key"),
                            rs.getString("receiver_name"),
                            rs.getString("signature"),
                            rs.getString("tx_hash"),
                            rs.getString("block_hash"),
                            rs.getTimestamp("block_timestamp").getTime()
                        ));
                    }
                }
            }
        }
        return entries;
    }

    // Throws SecurityException if callerPK has no legitimate relationship to the asset.
    // ADMINs bypass the relationship check entirely.
    void checkAccess(Connection conn, String assetId, String callerPK) throws SQLException {
        // 1. Look up caller's role.
        String role = null;
        String accountStatus = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role, account_status FROM dbo.Users WHERE public_key = ?")) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    role = rs.getString("role");
                    accountStatus = rs.getString("account_status");
                }
            }
        }

        validateActiveCaller(role, accountStatus);

        // ADMINs can see everything.
        if ("ADMIN".equals(role)) return;

        // Non-ADMINs must be an endpoint, the current holder, or an actor on any
        // ledger transaction. Custody acceptance records a new courier as the tx
        // receiver/toPK, so both ledger sides are required for downstream couriers.
        String relSql =
            "SELECT 1 FROM dbo.ShipmentAsset " +
            "WHERE asset_id = ? AND (sender_public_key = ? OR intended_receiver_public_key = ? " +
            "OR current_holder_public_key = ?) " +
            "UNION " +
            "SELECT 1 FROM dbo.LedgerTransaction " +
            "WHERE asset_id = ? AND (sender_public_key = ? OR receiver_public_key = ?)";

        try (PreparedStatement ps = conn.prepareStatement(relSql)) {
            ps.setString(1, assetId);
            ps.setString(2, callerPK);
            ps.setString(3, callerPK);
            ps.setString(4, callerPK);
            ps.setString(5, assetId);
            ps.setString(6, callerPK);
            ps.setString(7, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SecurityException("Access denied: not a party to this shipment");
                }
            }
        }
    }

    static void validateActiveCaller(String role, String accountStatus) {
        if (role == null || accountStatus == null) {
            throw new SecurityException("Caller not recognised");
        }
        if (!"ACTIVE".equals(accountStatus)) {
            throw new SecurityException("ACTIVE account required");
        }
    }
}
