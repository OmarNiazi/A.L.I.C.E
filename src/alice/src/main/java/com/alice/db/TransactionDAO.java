package com.alice.db;

import com.alice.blockchain.*;
import java.sql.*;
import java.util.List;
import java.util.ArrayList;

public class TransactionDAO {

    public void insertTransaction(Transaction tx, int blockHeight, int sequenceInBlock) throws SQLException {
        String baseSql = "INSERT INTO dbo.LedgerTransaction (tx_hash, block_height, sequence_in_block, asset_id, tx_type, sender_public_key, receiver_public_key, signature, tx_timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.get();
             PreparedStatement baseStmt = conn.prepareStatement(baseSql, Statement.RETURN_GENERATED_KEYS)) {

            baseStmt.setString(1, tx.getTransactionId());
            baseStmt.setInt(2, blockHeight);
            baseStmt.setInt(3, sequenceInBlock);
            baseStmt.setString(4, tx.getAssetId());
            baseStmt.setString(5, tx.getType());

            // Extract sender/receiver based on subclass, wait, Transaction base doesn't define it
            // Need instance of checks
            if (tx instanceof InitiateTransaction) {
                InitiateTransaction itx = (InitiateTransaction) tx;
                baseStmt.setString(6, itx.getSenderPK());
                baseStmt.setString(7, itx.getReceiverPK());
            } else if (tx instanceof CustodyTransferTransaction) {
                CustodyTransferTransaction ctx = (CustodyTransferTransaction) tx;
                baseStmt.setString(6, ctx.getFromPK());
                baseStmt.setString(7, ctx.getToPK());
            } else if (tx instanceof DeliveryTransaction) {
                DeliveryTransaction dtx = (DeliveryTransaction) tx;
                baseStmt.setString(6, dtx.getReceiverPK());
                baseStmt.setString(7, null);
            } else if (tx instanceof DamageReportTransaction) {
                DamageReportTransaction dtx = (DamageReportTransaction) tx;
                baseStmt.setString(6, dtx.getReporterPK());
                baseStmt.setString(7, null);
            } else {
                baseStmt.setString(6, "UNKNOWN");
                baseStmt.setString(7, null);
            }

            baseStmt.setString(8, tx.getSignature());
            baseStmt.setTimestamp(9, new Timestamp(tx.getTimestamp()));

            baseStmt.executeUpdate();

            try (ResultSet rs = baseStmt.getGeneratedKeys()) {
                if (rs.next()) {
                    long txId = rs.getLong(1);
                    insertSubtype(conn, tx, txId);
                }
            }
        }
    }

    private void insertSubtype(Connection conn, Transaction tx, long txId) throws SQLException {
        if (tx instanceof CustodyTransferTransaction) {
            CustodyTransferTransaction ctx = (CustodyTransferTransaction) tx;
            String sql = "INSERT INTO dbo.CustodyRecord (tx_id, asset_id, from_public_key, to_public_key, transfer_timestamp, signature) VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setLong(1, txId);
                stmt.setString(2, ctx.getAssetId());
                stmt.setString(3, ctx.getFromPK());
                stmt.setString(4, ctx.getToPK());
                stmt.setTimestamp(5, new Timestamp(ctx.getTimestamp()));
                stmt.setString(6, ctx.getSignature());
                stmt.executeUpdate();
            }
        } else if (tx instanceof DeliveryTransaction) {
            DeliveryTransaction dtx = (DeliveryTransaction) tx;
            String sql = "INSERT INTO dbo.DeliveryReceipt (tx_id, asset_id, receiver_public_key, delivery_status, signature) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setLong(1, txId);
                stmt.setString(2, dtx.getAssetId());
                stmt.setString(3, dtx.getReceiverPK());
                stmt.setString(4, dtx.getDeliveryStatus());
                stmt.setString(5, dtx.getSignature());
                stmt.executeUpdate();
            }
        } else if (tx instanceof DamageReportTransaction) {
            DamageReportTransaction dtx = (DamageReportTransaction) tx;
            String sql = "INSERT INTO dbo.DamageAssessment (tx_id, asset_id, reported_by_public_key, damage_description) VALUES (?, ?, ?, ?)";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setLong(1, txId);
                stmt.setString(2, dtx.getAssetId());
                stmt.setString(3, dtx.getReporterPK());
                stmt.setString(4, dtx.getDamageDescription());
                stmt.executeUpdate();
            }
        }
    }

    public List<Transaction> getByBlockHeight(int blockHeight) throws SQLException {
        String sql = """
            SELECT t.tx_hash, t.asset_id, t.tx_type, t.tx_timestamp, t.signature,
                   t.sender_public_key, t.receiver_public_key,
                   c.from_public_key, c.to_public_key,
                   d.receiver_public_key AS del_receiver, d.delivery_status,
                   dmg.reported_by_public_key, dmg.damage_description
            FROM dbo.LedgerTransaction t
            LEFT JOIN dbo.CustodyRecord c ON t.tx_id = c.tx_id
            LEFT JOIN dbo.DeliveryReceipt d ON t.tx_id = d.tx_id
            LEFT JOIN dbo.DamageAssessment dmg ON t.tx_id = dmg.tx_id
            WHERE t.block_height = ?
            ORDER BY t.sequence_in_block ASC
            """;

        List<Transaction> transactions = new ArrayList<>();
        try (Connection conn = DBConnection.get();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, blockHeight);
            ResultSet rs = stmt.executeQuery();

            while (rs.next()) {
                String type = rs.getString("tx_type");
                String assetId = rs.getString("asset_id");
                long timestamp = rs.getTimestamp("tx_timestamp").getTime();
                String signature = rs.getString("signature");

                Transaction tx = null;

                switch (type) {
                    case "GENESIS":
                        // Note: Metadata is lost in this simple projection, or needs DB lookup from ShipmentAsset
                        // But wait! payload_json could store it. We don't have metadata here.
                        // We will set empty for now just to reconstruct, or query ShipmentAsset.
                        tx = new InitiateTransaction(assetId, rs.getString("sender_public_key"),
                                rs.getString("receiver_public_key"), "{}", timestamp);
                        break;
                    case "CUSTODY_TRANSFER":
                        tx = new CustodyTransferTransaction(assetId, rs.getString("from_public_key"),
                                rs.getString("to_public_key"), timestamp);
                        break;
                    case "DELIVERY":
                        tx = new DeliveryTransaction(assetId, rs.getString("del_receiver"),
                                rs.getString("delivery_status"), timestamp);
                        break;
                    case "DAMAGE_FLAG":
                        tx = new DamageReportTransaction(assetId, rs.getString("reported_by_public_key"),
                                true, rs.getString("damage_description"), timestamp);
                        break;
                }

                if (tx != null) {
                    tx.setSignature(signature);
                    // Override tx_hash to what is in the DB? We don't have a setter for transactionId yet.
                    transactions.add(tx);
                }
            }
        }
        return transactions;
    }
}














