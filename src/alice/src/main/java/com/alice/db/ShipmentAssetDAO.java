package com.alice.db;

import com.alice.model.ShipmentAsset;
import java.sql.*;
import java.util.UUID;

public class ShipmentAssetDAO {

    public void insert(ShipmentAsset asset) throws SQLException {
        String sql = "INSERT INTO dbo.ShipmentAsset (asset_id, sender_public_key, intended_receiver_public_key, metadata_json, current_holder_public_key, current_status, is_damaged, genesis_timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.get();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, asset.getAssetId());
            stmt.setString(2, asset.getSenderPK());
            stmt.setString(3, asset.getIntendedReceiverPK());
            stmt.setString(4, asset.getMetadataJson());
            stmt.setString(5, asset.getCurrentHolderPK()); // Genesis holder = sender
            stmt.setString(6, asset.getCurrentStatus().name());
            stmt.setBoolean(7, asset.isDamaged());
            stmt.setTimestamp(8, new Timestamp(asset.getGenesisTimestamp()));

            stmt.executeUpdate();
        }
    }

    public ShipmentAsset getById(String assetId) throws SQLException {
        String sql = "SELECT * FROM dbo.ShipmentAsset WHERE asset_id = ?";

        try (Connection conn = DBConnection.get();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, assetId);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                boolean isDamaged = rs.getBoolean("is_damaged");
                return new ShipmentAsset(
                    rs.getString("asset_id").toLowerCase(),
                    rs.getString("sender_public_key"),
                    rs.getString("intended_receiver_public_key"),
                    rs.getString("metadata_json"),
                    rs.getString("current_holder_public_key"),
                    ShipmentAsset.Status.valueOf(rs.getString("current_status")),
                    isDamaged,
                    rs.getTimestamp("genesis_timestamp").getTime()
                );
            }
        }
        return null;
    }

    public void updateStatus(ShipmentAsset asset) throws SQLException {
        String sql = "UPDATE dbo.ShipmentAsset SET current_holder_public_key = ?, current_status = ?, is_damaged = ? WHERE asset_id = ?";

        try (Connection conn = DBConnection.get();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, asset.getCurrentHolderPK());
            stmt.setString(2, asset.getCurrentStatus().name());
            stmt.setBoolean(3, asset.isDamaged());
            stmt.setString(4, asset.getAssetId());

            stmt.executeUpdate();
        }
    }
}















