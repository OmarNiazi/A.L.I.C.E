package com.alice.api.db;

import com.alice.api.dto.IntegrityCheckResponse;
import com.alice.api.dto.IntegrityHistoryResponse;
import com.alice.api.util.CryptoUtil;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class IntegrityDAO {

    private static final String GENESIS_PREV_HASH = "0".repeat(64);

    private final DataSource dataSource;

    public IntegrityDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public IntegrityCheckResponse runCheck(String callerPK) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            checkAdmin(conn, callerPK);

            List<BlockRow> blocks = loadBlocks(conn);
            int blocksChecked = blocks.size();

            String result = "INTACT";
            Integer mismatchHeight = null;
            String notes = null;
            String prevBlockHash = null;

            outer:
            for (int i = 0; i < blocks.size(); i++) {
                BlockRow b = blocks.get(i);

                if (i == 0) {
                    if (!GENESIS_PREV_HASH.equals(b.previousHash)) {
                        result = "TAMPERED";
                        mismatchHeight = b.height;
                        notes = "First block previous_hash != 0^64 (height " + b.height + ")";
                        break;
                    }
                } else if (!b.previousHash.equals(prevBlockHash)) {
                    result = "TAMPERED";
                    mismatchHeight = b.height;
                    notes = "previous_hash does not link to prior block_hash (height " + b.height + ")";
                    break;
                }

                List<TxRow> txs = loadTxsForBlock(conn, b.height);
                List<String> txHashes = new ArrayList<>(txs.size());

                for (TxRow tx : txs) {
                    if (tx.payloadJson == null) {
                        result = "INCOMPLETE";
                        mismatchHeight = b.height;
                        notes = "payload_json missing at height " + b.height
                            + ", sequence " + tx.sequenceInBlock;
                        break outer;
                    }
                    String recomputed = CryptoUtil.sha256(
                        tx.payloadJson + (tx.signature != null ? tx.signature : ""));
                    if (!recomputed.equals(tx.txHash)) {
                        result = "TAMPERED";
                        mismatchHeight = b.height;
                        notes = "tx_hash mismatch at height " + b.height
                            + ", sequence " + tx.sequenceInBlock;
                        break outer;
                    }
                    txHashes.add(tx.txHash);
                }

                String recomputedMerkle = computeMerkle(txHashes);
                if (b.merkleRoot == null || !recomputedMerkle.equals(b.merkleRoot)) {
                    result = "TAMPERED";
                    mismatchHeight = b.height;
                    notes = "merkle_root mismatch at height " + b.height;
                    break;
                }

                String recomputedBlockHash = CryptoUtil.sha256(
                    b.height + b.previousHash + b.merkleRoot + b.blockTimestamp);
                if (!recomputedBlockHash.equals(b.blockHash)) {
                    result = "TAMPERED";
                    mismatchHeight = b.height;
                    notes = "block_hash mismatch at height " + b.height;
                    break;
                }

                prevBlockHash = b.blockHash;
            }

            long performedAt = writeLog(conn, callerPK, blocksChecked, result, mismatchHeight, notes);
            return new IntegrityCheckResponse(result, blocksChecked, mismatchHeight, notes, performedAt);
        }
    }

    public List<IntegrityHistoryResponse> getHistory(String callerPK, int limit) throws SQLException {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("limit must be between 1 and 100");
        }

        String sql = """
            SELECT TOP (?)
                   log.check_id,
                   log.performed_at,
                   log.performed_by_public_key,
                   COALESCE(NULLIF(u.friendly_name, ''), u.username, 'System') AS performed_by_name,
                   log.blocks_checked,
                   log.result,
                   log.mismatched_block_height,
                   log.notes
            FROM dbo.IntegrityCheckLog log
            LEFT JOIN dbo.Users u ON u.public_key = log.performed_by_public_key
            ORDER BY log.performed_at DESC, log.check_id DESC
            """;

        try (Connection conn = dataSource.getConnection()) {
            checkAdmin(conn, callerPK);
            List<IntegrityHistoryResponse> rows = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int mismatch = rs.getInt("mismatched_block_height");
                        Integer mismatchHeight = rs.wasNull() ? null : mismatch;
                        rows.add(new IntegrityHistoryResponse(
                            rs.getLong("check_id"),
                            rs.getTimestamp("performed_at").getTime(),
                            rs.getString("performed_by_public_key"),
                            rs.getString("performed_by_name"),
                            rs.getInt("blocks_checked"),
                            rs.getString("result"),
                            mismatchHeight,
                            rs.getString("notes")
                        ));
                    }
                }
            }
            return rows;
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

    private List<BlockRow> loadBlocks(Connection conn) throws SQLException {
        List<BlockRow> rows = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                 "SELECT block_height, block_hash, previous_hash, merkle_root, block_timestamp " +
                 "FROM dbo.Block ORDER BY block_height")) {
            while (rs.next()) {
                rows.add(new BlockRow(
                    rs.getInt("block_height"),
                    rs.getString("block_hash"),
                    rs.getString("previous_hash"),
                    rs.getString("merkle_root"),
                    rs.getTimestamp("block_timestamp").getTime()
                ));
            }
        }
        return rows;
    }

    private List<TxRow> loadTxsForBlock(Connection conn, int blockHeight) throws SQLException {
        List<TxRow> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT tx_hash, signature, payload_json, sequence_in_block " +
                "FROM dbo.LedgerTransaction WHERE block_height = ? ORDER BY sequence_in_block")) {
            ps.setInt(1, blockHeight);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new TxRow(
                        rs.getString("tx_hash"),
                        rs.getString("signature"),
                        rs.getString("payload_json"),
                        rs.getInt("sequence_in_block")
                    ));
                }
            }
        }
        return rows;
    }

    private String computeMerkle(List<String> txHashes) {
        if (txHashes.isEmpty()) return CryptoUtil.sha256("");
        StringBuilder sb = new StringBuilder();
        for (String h : txHashes) sb.append(h);
        return CryptoUtil.sha256(sb.toString());
    }

    private long writeLog(Connection conn, String callerPK, int blocksChecked,
                          String result, Integer mismatchHeight, String notes) throws SQLException {
        String sql = "INSERT INTO dbo.IntegrityCheckLog " +
                     "(performed_by_public_key, blocks_checked, result, mismatched_block_height, notes) " +
                     "OUTPUT INSERTED.performed_at " +
                     "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, callerPK);
            ps.setInt(2, blocksChecked);
            ps.setString(3, result);
            if (mismatchHeight == null) ps.setNull(4, Types.INTEGER); else ps.setInt(4, mismatchHeight);
            if (notes == null) ps.setNull(5, Types.NVARCHAR); else ps.setString(5, notes);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getTimestamp(1).getTime();
            }
        }
    }

    private record BlockRow(int height, String blockHash, String previousHash,
                            String merkleRoot, long blockTimestamp) {}

    private record TxRow(String txHash, String signature, String payloadJson, int sequenceInBlock) {}
}
