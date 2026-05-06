package com.alice.api.db;

import com.alice.api.dto.AssetStatusResponse;
import com.alice.api.dto.AuditEntryResponse;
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

    public AssetStatusResponse getAssetStatus(String assetId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetAssetStatus(?)}")) {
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

    public List<AuditEntryResponse> getAssetTrail(String assetId) throws SQLException {
        List<AuditEntryResponse> entries = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             CallableStatement cs = conn.prepareCall("{CALL dbo.sp_GetAssetTrail(?)}")) {
            cs.setString(1, assetId);
            try (ResultSet rs = cs.executeQuery()) {
                while (rs.next()) {
                    Timestamp receiverTs = rs.getTimestamp("tx_timestamp");
                    entries.add(new AuditEntryResponse(
                        rs.getLong("tx_id"),
                        rs.getInt("block_height"),
                        rs.getInt("sequence_in_block"),
                        rs.getString("tx_type"),
                        receiverTs != null ? receiverTs.getTime() : 0L,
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
        return entries;
    }
}
