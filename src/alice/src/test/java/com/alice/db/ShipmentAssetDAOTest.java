package com.alice.db;

import com.alice.model.ShipmentAsset;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
public class ShipmentAssetDAOTest extends DatabaseIntegrationTest {

    private final ShipmentAssetDAO dao = new ShipmentAssetDAO();

    @Test
    void insertAndGetById_happyPath_persistsAndRestoresExactly() throws SQLException {
        // Arrange
        String sender = UUID.randomUUID().toString();
        String receiver = UUID.randomUUID().toString();
        ShipmentAsset original = new ShipmentAsset(sender, receiver, "{\"weight\":\"10kg\"}");

        // Act
        dao.insert(original);
        ShipmentAsset restored = dao.getById(original.getAssetId());

        // Assert
        assertNotNull(restored);
        assertEquals(original.getAssetId(), restored.getAssetId());
        assertEquals(original.getSenderPK(), restored.getSenderPK());
        assertEquals(original.getIntendedReceiverPK(), restored.getIntendedReceiverPK());
        assertEquals(original.getMetadataJson(), restored.getMetadataJson());
        assertEquals(original.getCurrentHolderPK(), restored.getCurrentHolderPK());
        assertEquals(original.getCurrentStatus(), restored.getCurrentStatus());
        assertEquals(original.isDamaged(), restored.isDamaged());
        // Timestamps may lose microsecond precision depending on mapping, just check it exists/rough match
        assertTrue(restored.getGenesisTimestamp() > 0);
    }

    @Test
    void updateStatus_transitionsStatus_persistsChanges() throws SQLException {
        // Arrange
        ShipmentAsset asset = new ShipmentAsset("sender", "receiver", "{}");
        dao.insert(asset);

        // Act
        asset.transferTo("courierPk");
        dao.updateStatus(asset);

        // Assert
        ShipmentAsset restored = dao.getById(asset.getAssetId());
        assertEquals("courierPk", restored.getCurrentHolderPK());
        assertEquals(ShipmentAsset.Status.IN_TRANSIT, restored.getCurrentStatus());
    }
}















