package com.alice.api.db;

import com.alice.api.dto.ReceiverDashboardResponse;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class ReceiverDashboardDAO {

    private final DataSource dataSource;

    public ReceiverDashboardDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public ReceiverDashboardResponse getDashboard(String callerPK) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            checkCallerAccess(conn, callerPK);

            int incomingCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE intended_receiver_public_key = ?", callerPK);

            int inTransitCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE intended_receiver_public_key = ? AND current_status = 'IN_TRANSIT'", callerPK);

            int deliveredCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE intended_receiver_public_key = ? " +
                "AND current_status IN ('DELIVERED', 'DELIVERED_DAMAGED')", callerPK);

            int damagedCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE intended_receiver_public_key = ? AND is_damaged = 1", callerPK);

            int awaitingDeliveryCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE intended_receiver_public_key = ? " +
                "AND current_status NOT IN ('DELIVERED', 'DELIVERED_DAMAGED')", callerPK);

            List<ReceiverDashboardResponse.PackageRow> recentPackages = getRecentPackages(conn, callerPK);

            return new ReceiverDashboardResponse(
                incomingCount,
                inTransitCount,
                deliveredCount,
                damagedCount,
                awaitingDeliveryCount,
                recentPackages
            );
        }
    }

    private List<ReceiverDashboardResponse.PackageRow> getRecentPackages(Connection conn, String callerPK)
            throws SQLException {
        String sql = """
            SELECT TOP (10)
                   CONVERT(varchar(36), sa.asset_id)           AS asset_id,
                   COALESCE(sender.friendly_name, sender.username,
                            LEFT(sa.sender_public_key, 12))     AS sender_name,
                   COALESCE(holder.friendly_name, holder.username,
                            LEFT(sa.current_holder_public_key, 12)) AS current_holder_name,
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
            LEFT JOIN dbo.Users holder ON holder.public_key = sa.current_holder_public_key
            WHERE sa.intended_receiver_public_key = ?
            ORDER BY sa.last_updated DESC
            """;

        List<ReceiverDashboardResponse.PackageRow> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp lastUpdated = rs.getTimestamp("last_updated");
                    rows.add(new ReceiverDashboardResponse.PackageRow(
                        rs.getString("asset_id"),
                        rs.getString("sender_name"),
                        rs.getString("current_holder_name"),
                        rs.getString("current_status"),
                        lastUpdated != null ? lastUpdated.getTime() : 0L,
                        rs.getInt("block_height")
                    ));
                }
            }
        }
        return rows;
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
        if (!"RECEIVER".equals(role) && !"ADMIN".equals(role)) {
            throw new SecurityException("RECEIVER or ADMIN role required");
        }
    }
}
