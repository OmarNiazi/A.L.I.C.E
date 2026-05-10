package com.alice.api.db;

import com.alice.api.dto.AuditEntryResponse;
import com.alice.api.dto.AssetStatusResponse;
import com.alice.api.dto.DashboardSummaryResponse;
import com.alice.api.dto.SenderDashboardResponse;
import com.alice.api.dto.UserDirectoryResponse;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class DashboardDAO {

    private final DataSource dataSource;

    public DashboardDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public DashboardSummaryResponse getDashboardSummary() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            int blockHeight = 0, blocksToday = 0, activeAssets = 0, inTransit = 0, delivered = 0, totalUsers = 0, adminUsers = 0;
            String lastIntegrityResult = "UNKNOWN";
            long lastIntegrityTime = 0;
            int lastIntegrityBlocks = 0;

            // 1. Get summary counts and integrity log
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetDashboardSummary()}")) {
                boolean hasResultSet = cs.execute();
                if (hasResultSet) {
                    try (ResultSet rs = cs.getResultSet()) {
                        if (rs.next()) {
                            blockHeight = rs.getInt("block_height");
                            blocksToday = rs.getInt("blocks_today");
                            activeAssets = rs.getInt("active_assets");
                            inTransit = rs.getInt("in_transit");
                            delivered = rs.getInt("delivered");
                            totalUsers = rs.getInt("total_users");
                            adminUsers = rs.getInt("admin_users");
                        }
                    }
                }

                if (cs.getMoreResults()) {
                    try (ResultSet rs = cs.getResultSet()) {
                        if (rs.next()) {
                            lastIntegrityResult = rs.getString("result");
                            Timestamp ts = rs.getTimestamp("performed_at");
                            lastIntegrityTime = ts != null ? ts.getTime() : 0;
                            lastIntegrityBlocks = rs.getInt("blocks_checked");
                        }
                    }
                }
            }

            // 2. Get recent activity
            List<AuditEntryResponse> recentActivity = new ArrayList<>();
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetGlobalActivity(?)}")) {
                cs.setInt(1, 10);
                try (ResultSet rs = cs.executeQuery()) {
                    while (rs.next()) {
                        Timestamp txTs = rs.getTimestamp("tx_timestamp");
                        Timestamp blockTs = rs.getTimestamp("block_timestamp");
                        recentActivity.add(new AuditEntryResponse(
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
                            blockTs != null ? blockTs.getTime() : 0L
                        ));
                    }
                }
            }

            // 3. Get chain tip
            List<DashboardSummaryResponse.BlockResponse> chainTip = new ArrayList<>();
            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetChainTip()}")) {
                try (ResultSet rs = cs.executeQuery()) {
                    while (rs.next()) {
                        Timestamp blockTs = rs.getTimestamp("block_timestamp");
                        chainTip.add(new DashboardSummaryResponse.BlockResponse(
                            rs.getInt("block_height"),
                            rs.getString("block_hash"),
                            blockTs != null ? blockTs.getTime() : 0L
                        ));
                    }
                }
            }

            return new DashboardSummaryResponse(
                blockHeight, blocksToday, activeAssets, inTransit, delivered, totalUsers, adminUsers,
                lastIntegrityResult, lastIntegrityTime, lastIntegrityBlocks, recentActivity, chainTip
            );
        }
    }

    public SenderDashboardResponse getSenderDashboard(String senderPK) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            int total = 0, inTransit = 0, delivered = 0, damage = 0, awaiting = 0, signedTxCount = 0;
            List<AssetStatusResponse> shipments = new ArrayList<>();

            try (CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetSenderDashboard(?)}")) {
                cs.setString(1, senderPK);
                boolean hasResultSet = cs.execute();

                // 1. Summary
                if (hasResultSet) {
                    try (ResultSet rs = cs.getResultSet()) {
                        if (rs.next()) {
                            total = rs.getInt("total_shipments");
                            inTransit = rs.getInt("in_transit");
                            delivered = rs.getInt("delivered");
                            damage = rs.getInt("damage_reports");
                            awaiting = rs.getInt("awaiting_courier");
                        }
                    }
                }

                // 2. Table
                if (cs.getMoreResults()) {
                    try (ResultSet rs = cs.getResultSet()) {
                        while (rs.next()) {
                            Timestamp genesisTs = rs.getTimestamp("genesis_timestamp");
                            Timestamp lastUpdatedTs = rs.getTimestamp("last_updated");
                            shipments.add(new AssetStatusResponse(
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
                                genesisTs != null ? genesisTs.getTime() : 0L,
                                lastUpdatedTs != null ? lastUpdatedTs.getTime() : 0L
                            ));
                        }
                    }
                }

                // 3. Wallet
                if (cs.getMoreResults()) {
                    try (ResultSet rs = cs.getResultSet()) {
                        if (rs.next()) {
                            signedTxCount = rs.getInt("signed_tx_count");
                        }
                    }
                }
            }

            return new SenderDashboardResponse(
                total, inTransit, delivered, damage, awaiting, signedTxCount, shipments
            );
        }
    }

    public List<UserDirectoryResponse> getDirectory() throws SQLException {
        List<UserDirectoryResponse> users = new ArrayList<>();
        String sql = "SELECT u.public_key, u.username, u.friendly_name, u.role, u.created_at, " +
                     " (SELECT COUNT(*) FROM ( " +
                     "    SELECT sender_public_key FROM dbo.InitiateTransactions WHERE sender_public_key = u.public_key " +
                     "    UNION ALL " +
                     "    SELECT sender_public_key FROM dbo.CustodyTransferTransactions WHERE sender_public_key = u.public_key " +
                     "    UNION ALL " +
                     "    SELECT reporter_public_key FROM dbo.DamageReportTransactions WHERE reporter_public_key = u.public_key " +
                     "    UNION ALL " +
                     "    SELECT courier_public_key FROM dbo.DeliveryTransactions WHERE courier_public_key = u.public_key " +
                     " ) AS txs) as tx_count " +
                     "FROM dbo.Users u " +
                     "ORDER BY u.role, u.friendly_name";
        
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp ts = rs.getTimestamp("created_at");
                users.add(new UserDirectoryResponse(
                    rs.getString("public_key"),
                    rs.getString("username"),
                    rs.getString("friendly_name"),
                    rs.getString("role"),
                    ts != null ? ts.getTime() : 0L,
                    rs.getInt("tx_count")
                ));
            }
        }
        return users;
    }
}
