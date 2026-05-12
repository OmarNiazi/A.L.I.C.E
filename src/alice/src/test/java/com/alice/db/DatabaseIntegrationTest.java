package com.alice.db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public abstract class DatabaseIntegrationTest {

    @BeforeEach
    protected void setupDatabase() throws SQLException {
        try (Connection conn = DBConnection.get();
             Statement stmt = conn.createStatement()) {

            // Delete in proper FK order
            stmt.execute("DELETE FROM dbo.AuthenticationSession");
            stmt.execute("DELETE FROM dbo.IdentityAlias");
            stmt.execute("DELETE FROM dbo.DamageAssessment");
            stmt.execute("DELETE FROM dbo.DeliveryReceipt");
            stmt.execute("DELETE FROM dbo.CustodyRecord");
            stmt.execute("DELETE FROM dbo.LedgerTransaction");
            stmt.execute("DELETE FROM dbo.Block");
            stmt.execute("DELETE FROM dbo.ShipmentAsset");
            stmt.execute("DELETE FROM dbo.Users");
        }
    }
}















