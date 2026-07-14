package com.alice.api.db;

import com.alice.api.dto.CourierDashboardResponse;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class CourierDashboardDAO {

    private final DataSource dataSource;

    public CourierDashboardDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public CourierDashboardResponse getDashboard(String callerPK) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            checkCallerAccess(conn, callerPK);

            int heldCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE current_holder_public_key = ? AND current_status IN ('IN_TRANSIT', 'DAMAGED')", callerPK);

            int pickupReadyCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE current_holder_public_key != ? AND current_status = 'CREATED'", callerPK);

            int deliveryTotalCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.CustodyRecord WHERE to_public_key = ?", callerPK);

            int damagedCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE current_holder_public_key = ? AND is_damaged = 1", callerPK);

            String latestDamagedAssetId = queryLatestDamagedAssetId(conn, callerPK);
            List<CourierDashboardResponse.PackageRow> recentPackages = getRecentPackages(conn, callerPK);

            return new CourierDashboardResponse(
                heldCount,
                pickupReadyCount,
                deliveryTotalCount,
                damagedCount,
                latestDamagedAssetId,
                recentPackages
            );
        }
    }

    private List<CourierDashboardResponse.PackageRow> getRecentPackages(Connection conn, String callerPK)
            throws SQLException {
        String sql = """
            SELECT TOP (20)
                   CONVERT(varchar(36), sa.asset_id)           AS asset_id,
                   COALESCE(sender.friendly_name, sender.username,
                            LEFT(sa.sender_public_key, 12))     AS sender_name,
                   COALESCE(recv.friendly_name, recv.username,
                            LEFT(sa.intended_receiver_public_key, 12)) AS receiver_name,
                   sa.current_status,
                   sa.last_updated,
                   ISNULL(
                       (SELECT TOP (1) lt.block_height
                        FROM dbo.LedgerTransaction lt
                        WHERE lt.asset_id = sa.asset_id
                        ORDER BY lt.block_height DESC),
                       0
                   )                                            AS block_height
            FROM dbo.ShipmentAsset sa
            LEFT JOIN dbo.Users sender ON sender.public_key = sa.sender_public_key
            LEFT JOIN dbo.Users recv   ON recv.public_key   = sa.intended_receiver_public_key
            WHERE sa.current_holder_public_key = ?
               OR sa.current_status = 'CREATED'
            ORDER BY CASE WHEN sa.current_status = 'CREATED' THEN 0 ELSE 1 END,
                     sa.last_updated DESC
            """;

        List<CourierDashboardResponse.PackageRow> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp lastUpdated = rs.getTimestamp("last_updated");
                    rows.add(new CourierDashboardResponse.PackageRow(
                        rs.getString("asset_id"),
                        rs.getString("sender_name"),
                        rs.getString("receiver_name"),
                        rs.getString("current_status"),
                        lastUpdated != null ? lastUpdated.getTime() : 0L,
                        rs.getInt("block_height")
                    ));
                }
            }
        }
        return rows;
    }

    private String queryLatestDamagedAssetId(Connection conn, String callerPK) throws SQLException {
        String sql = """
            SELECT TOP (1) CONVERT(varchar(36), asset_id) AS asset_id
            FROM dbo.ShipmentAsset
            WHERE current_holder_public_key = ? AND is_damaged = 1
            ORDER BY last_updated DESC
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("asset_id") : null;
            }
        }
    }

    private int queryInt(Connection conn, String sql, String param) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private void checkCallerAccess(Connection conn, String callerPK) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role, account_status FROM dbo.Users WHERE public_key = ?")) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    validateDashboardCaller(null, null);
                    return;
                }
                validateDashboardCaller(
                    rs.getString("role"), rs.getString("account_status"));
            }
        }
    }

    static void validateDashboardCaller(String role, String accountStatus) {
        if (role == null) {
            throw new SecurityException("Caller not recognised");
        }
        if (!"ACTIVE".equals(accountStatus)) {
            throw new SecurityException("ACTIVE account required");
        }
        if (!"COURIER".equals(role) && !"ADMIN".equals(role)) {
            throw new SecurityException("COURIER or ADMIN role required");
        }
    }
}
