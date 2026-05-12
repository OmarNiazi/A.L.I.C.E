package com.alice.db;

import com.alice.blockchain.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
public class BlockDAOTest extends DatabaseIntegrationTest {

    private final BlockDAO blockDAO = new BlockDAO();
    private final ShipmentAssetDAO assetDAO = new ShipmentAssetDAO();

    @Test
    void insertBlock_withTransactions_persistsSuccessfully() throws SQLException {
        // We must have an asset for the FK constraint in LedgerTransaction
        String assetId = UUID.randomUUID().toString();
        // Skip actual domain logic for asset creation in DB, cheat insert:
        try (Connection conn = DBConnection.get();
             PreparedStatement stmt = conn.prepareStatement("INSERT INTO dbo.ShipmentAsset (asset_id, sender_public_key, intended_receiver_public_key, current_holder_public_key, current_status, is_damaged, genesis_timestamp) VALUES (?, 's', 'r', 's', 'CREATED', 0, GETDATE())")) {
            stmt.setString(1, assetId);
            stmt.executeUpdate();
        }

        Block block = new Block(1, "0000000000000000000000000000000000000000000000000000000000000000", System.currentTimeMillis());

        InitiateTransaction tx1 = new InitiateTransaction(assetId, "sender", "receiver", "{}", System.currentTimeMillis());
        tx1.setSignature("sig1");
        block.addTransaction(tx1);

        CustodyTransferTransaction tx2 = new CustodyTransferTransaction(assetId, "sender", "courier", System.currentTimeMillis());
        tx2.setSignature("sig2");
        block.addTransaction(tx2);

        block.finalise();

        blockDAO.insertBlock(block);

        TransactionDAO txDAO = new TransactionDAO();
        List<Transaction> txs = txDAO.getByBlockHeight(block.getHeight());

        assertEquals(2, txs.size());
        assertEquals("GENESIS", txs.get(0).getType());
        assertEquals("sig1", txs.get(0).getSignature());
        assertEquals("CUSTODY_TRANSFER", txs.get(1).getType());
        assertEquals("sig2", txs.get(1).getSignature());
    }
}















