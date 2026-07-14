package com.alice.api.db;

import com.alice.api.dto.SenderDashboardResponse;
import com.alice.api.dto.SenderShipmentResponse;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class SenderDashboardDAO {

    private final DataSource dataSource;

    public SenderDashboardDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public SenderDashboardResponse getDashboard(String callerPK) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            checkCallerAccess(conn, callerPK);

            int totalShipments = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset WHERE sender_public_key = ?", callerPK);
            int inTransitCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE sender_public_key = ? AND current_status = 'IN_TRANSIT'", callerPK);
            int deliveredCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE sender_public_key = ? AND current_status IN ('DELIVERED', 'DELIVERED_DAMAGED')",
                callerPK);
            int damageReportCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE sender_public_key = ? AND is_damaged = 1", callerPK);
            int awaitingAcceptanceCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.ShipmentAsset " +
                "WHERE sender_public_key = ? AND current_status = 'CREATED'", callerPK);

            String damageReportAssetId = queryFirstDamagedAssetId(conn, callerPK);
            int signedTxCount = queryInt(conn,
                "SELECT COUNT(*) FROM dbo.LedgerTransaction WHERE sender_public_key = ?", callerPK);
            List<SenderDashboardResponse.ShipmentRow> recentShipments = getRecentShipments(conn, callerPK);

            return new SenderDashboardResponse(
                totalShipments,
                inTransitCount,
                deliveredCount,
                damageReportCount,
                damageReportAssetId,
                awaitingAcceptanceCount,
                signedTxCount,
                recentShipments
            );
        }
    }

    /**
     * Returns the sender's complete shipment list, newest first. Unlike the dashboard
     * preview, this query is intentionally not capped with TOP (10).
     */
    public List<SenderShipmentResponse> getAllShipments(String callerPK) throws SQLException {
        String sql = """
            SELECT CONVERT(varchar(36), sa.asset_id)           AS asset_id,
                   COALESCE(recv.friendly_name, recv.username,
                            LEFT(sa.intended_receiver_public_key, 12)) AS receiver_name,
                   CASE
                       WHEN sa.current_status = 'CREATED' THEN '(awaiting)'
                       ELSE COALESCE(holder.friendly_name, holder.username,
                                     LEFT(sa.current_holder_public_key, 12))
                   END                                          AS current_holder_name,
                   sa.current_status,
                   sa.genesis_timestamp,
                   ISNULL(
                       (SELECT TOP (1) lt.block_height
                        FROM dbo.LedgerTransaction lt
                        WHERE lt.asset_id = sa.asset_id
                        ORDER BY lt.block_height DESC),
                       0
                   )                                            AS block_height
            FROM dbo.ShipmentAsset sa
            LEFT JOIN dbo.Users recv   ON recv.public_key   = sa.intended_receiver_public_key
            LEFT JOIN dbo.Users holder ON holder.public_key = sa.current_holder_public_key
            WHERE sa.sender_public_key = ?
            ORDER BY sa.genesis_timestamp DESC
            """;

        try (Connection conn = dataSource.getConnection()) {
            checkCallerAccess(conn, callerPK);
            List<SenderShipmentResponse> rows = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, callerPK);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Timestamp genesis = rs.getTimestamp("genesis_timestamp");
                        rows.add(new SenderShipmentResponse(
                            rs.getString("asset_id"),
                            rs.getString("receiver_name"),
                            rs.getString("current_holder_name"),
                            rs.getString("current_status"),
                            genesis != null ? genesis.getTime() : 0L,
                            rs.getInt("block_height")
                        ));
                    }
                }
            }
            return rows;
        }
    }

    private List<SenderDashboardResponse.ShipmentRow> getRecentShipments(Connection conn,
                                                                          String callerPK)
            throws SQLException {
        String sql = """
            SELECT TOP (10)
                   CONVERT(varchar(36), sa.asset_id)           AS asset_id,
                   COALESCE(recv.friendly_name, recv.username,
                            LEFT(sa.intended_receiver_public_key, 12)) AS receiver_name,
                   CASE
                       WHEN sa.current_status = 'CREATED' THEN '(awaiting)'
                       ELSE COALESCE(holder.friendly_name, holder.username,
                                     LEFT(sa.current_holder_public_key, 12))
                   END                                          AS current_holder_name,
                   sa.current_status,
                   sa.genesis_timestamp,
                   ISNULL(
                       (SELECT TOP (1) lt.block_height
                        FROM dbo.LedgerTransaction lt
                        WHERE lt.asset_id = sa.asset_id
                        ORDER BY lt.block_height DESC),
                       0
                   )                                            AS block_height
            FROM dbo.ShipmentAsset sa
            LEFT JOIN dbo.Users recv   ON recv.public_key   = sa.intended_receiver_public_key
            LEFT JOIN dbo.Users holder ON holder.public_key = sa.current_holder_public_key
            WHERE sa.sender_public_key = ?
            ORDER BY sa.genesis_timestamp DESC
            """;

        List<SenderDashboardResponse.ShipmentRow> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, callerPK);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp genesis = rs.getTimestamp("genesis_timestamp");
                    rows.add(new SenderDashboardResponse.ShipmentRow(
                        rs.getString("asset_id"),
                        rs.getString("receiver_name"),
                        rs.getString("current_holder_name"),
                        rs.getString("current_status"),
                        genesis != null ? genesis.getTime() : 0L,
                        rs.getInt("block_height")
                    ));
                }
            }
        }
        return rows;
    }

    private String queryFirstDamagedAssetId(Connection conn, String callerPK) throws SQLException {
        String sql = """
            SELECT TOP (1) CONVERT(varchar(36), asset_id) AS asset_id
            FROM dbo.ShipmentAsset
            WHERE sender_public_key = ? AND is_damaged = 1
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
        if (!"SENDER".equals(role) && !"ADMIN".equals(role)) {
            throw new SecurityException("SENDER or ADMIN role required");
        }
    }
}
