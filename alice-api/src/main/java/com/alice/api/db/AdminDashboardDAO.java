package com.alice.api.db;

import com.alice.api.dto.AdminDashboardResponse;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Repository
public class AdminDashboardDAO {

    private final DataSource dataSource;

    public AdminDashboardDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public AdminDashboardResponse getDashboard(String callerPK) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            checkAdmin(conn, callerPK);

            int blockHeight = queryInt(conn,
                "SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block");
            int blocksToday = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.Block " +
                "WHERE CONVERT(date, block_timestamp) = CONVERT(date, SYSUTCDATETIME())");
            int activeAssets = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE current_status IN ('CREATED', 'IN_TRANSIT', 'DAMAGED')");
            int inTransitAssets = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE current_status = 'IN_TRANSIT'");
            int deliveredAssets = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE current_status IN ('DELIVERED', 'DELIVERED_DAMAGED')");
            int registeredUsers = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.Users");
            int adminUsers = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.Users WHERE role = 'ADMIN'");
            int pendingDamageReports = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE is_damaged = 1");
            String databaseName = queryString(conn, "SELECT DB_NAME()");

            IntegritySummary integrity = getLastIntegrity(conn);
            List<AdminDashboardResponse.DashboardLedgerEntry> recentLedger = getRecentLedger(conn);
            List<AdminDashboardResponse.DashboardBlockEntry> chainTip = getChainTip(conn);

            return new AdminDashboardResponse(
                blockHeight,
                blocksToday,
                activeAssets,
                inTransitAssets,
                deliveredAssets,
                registeredUsers,
                adminUsers,
                integrity.result(),
                integrity.blocksChecked(),
                integrity.performedAt(),
                pendingDamageReports,
                databaseName,
                recentLedger,
                chainTip
            );
        }
    }

    private List<AdminDashboardResponse.DashboardLedgerEntry> getRecentLedger(Connection conn)
            throws SQLException {
        String sql = """
            SELECT TOP (7)
                   lt.block_height,
                   lt.tx_type,
                   CONVERT(varchar(36), lt.asset_id) AS asset_id,
                   COALESCE(sender.username, LEFT(lt.sender_public_key, 12)) AS sender_name,
                   COALESCE(receiver.username, LEFT(lt.receiver_public_key, 12), '') AS receiver_name,
                   lt.tx_timestamp,
                   lt.tx_hash,
                   b.block_hash,
                   CASE WHEN lt.tx_type = 'DAMAGE_FLAG' THEN 'FLAGGED' ELSE 'OK' END AS row_status
            FROM dbo.LedgerTransaction lt
            JOIN dbo.Block b ON b.block_height = lt.block_height
            LEFT JOIN dbo.Users sender ON sender.public_key = lt.sender_public_key
            LEFT JOIN dbo.Users receiver ON receiver.public_key = lt.receiver_public_key
            ORDER BY lt.block_height DESC, lt.sequence_in_block DESC
            """;

        List<AdminDashboardResponse.DashboardLedgerEntry> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp txTimestamp = rs.getTimestamp("tx_timestamp");
                rows.add(new AdminDashboardResponse.DashboardLedgerEntry(
                    rs.getInt("block_height"),
                    rs.getString("tx_type"),
                    rs.getString("asset_id"),
                    rs.getString("sender_name"),
                    rs.getString("receiver_name"),
                    txTimestamp != null ? txTimestamp.getTime() : 0L,
                    rs.getString("row_status"),
                    rs.getString("tx_hash"),
                    rs.getString("block_hash")
                ));
            }
        }
        return rows;
    }

    private List<AdminDashboardResponse.DashboardBlockEntry> getChainTip(Connection conn)
            throws SQLException {
        String sql = """
            SELECT TOP (7) block_height, block_hash, block_timestamp
            FROM dbo.Block
            ORDER BY block_height DESC
            """;

        List<AdminDashboardResponse.DashboardBlockEntry> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp blockTimestamp = rs.getTimestamp("block_timestamp");
                rows.add(new AdminDashboardResponse.DashboardBlockEntry(
                    rs.getInt("block_height"),
                    rs.getString("block_hash"),
                    blockTimestamp != null ? blockTimestamp.getTime() : 0L
                ));
            }
        }
        Collections.reverse(rows);
        return rows;
    }

    private IntegritySummary getLastIntegrity(Connection conn) throws SQLException {
        String sql = """
            SELECT TOP (1) result, blocks_checked, performed_at
            FROM dbo.IntegrityCheckLog
            ORDER BY performed_at DESC
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                Timestamp performedAt = rs.getTimestamp("performed_at");
                return new IntegritySummary(
                    rs.getString("result"),
                    rs.getInt("blocks_checked"),
                    performedAt != null ? performedAt.getTime() : 0L
                );
            }
        }
        return new IntegritySummary("NOT_RUN", 0, 0L);
    }

    private int queryInt(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private String queryString(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getString(1) : "";
        }
    }

    private void checkAdmin(Connection conn, String callerPK) throws SQLException {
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

        validateAdminCaller(role, accountStatus);
    }

    static void validateAdminCaller(String role, String accountStatus) {
        if (role == null || accountStatus == null) {
            throw new SecurityException("Caller not recognised");
        }
        if (!"ACTIVE".equals(accountStatus)) {
            throw new SecurityException("ACTIVE account required");
        }
        if (!"ADMIN".equals(role)) throw new SecurityException("ADMIN role required");
    }

    private record IntegritySummary(String result, int blocksChecked, long performedAt) {}
}
