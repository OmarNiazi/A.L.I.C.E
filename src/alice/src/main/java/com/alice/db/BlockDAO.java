package com.alice.db;

import com.alice.blockchain.*;
import java.sql.*;
import java.util.List;

public class BlockDAO {

    private final TransactionDAO txDAO = new TransactionDAO();

    public void insertBlock(Block block) throws SQLException {
        String sql = "INSERT INTO dbo.Block (block_height, block_hash, previous_hash, merkle_root, block_timestamp) VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.get();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            // auto-commit false is tricky if we use TxDAO that closes connection inside
            // DBConnection is a singleton getting closed prematurely?
            int currentHeight = getMaxBlockHeight(conn);
                int nextHeight = currentHeight + 1;

                stmt.setInt(1, nextHeight);
                stmt.setString(2, block.getCurrentHash());
                stmt.setString(3, block.getPreviousHash());
                stmt.setString(4, "TODO_MERKLE_ROOT"); // Update block model later if needed
                stmt.setTimestamp(5, new Timestamp(block.getTimestamp()));

                stmt.executeUpdate();

                List<Transaction> transactions = block.getTransactions();
                for (int i = 0; i < transactions.size(); i++) {
                    txDAO.insertTransaction(transactions.get(i), nextHeight, i + 1);
                }
        }
    }

    private int getMaxBlockHeight(Connection conn) throws SQLException {
        String sql = "SELECT ISNULL(MAX(block_height), 0) FROM dbo.Block";
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        }
        return 0;
    }
}














