package com.alice.api.db;

import com.alice.api.dto.CustodyContextResponse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@Tag("unit")
class CustodyContextDAOTest {

    private static final String ASSET_ID = "550e8400-e29b-41d4-a716-446655440000";
    private static final String MISSING_ASSET_ID = "550e8400-e29b-41d4-a716-446655440001";

    @Test
    void getCustodyContext_activeCourierAndCreatedAsset_returnsContext() throws Exception {
        Fixture fixture = new Fixture("COURIER", "ACTIVE", true, "CREATED");

        CustodyContextResponse result =
            fixture.dao.getCustodyContext(ASSET_ID, "courier-pk");

        assertNotNull(result);
        assertEquals(ASSET_ID, result.assetId());
        assertEquals("CREATED", result.currentStatus());
        assertEquals("holder-pk", result.currentHolderPK());
        assertEquals("Sender Name", result.senderName());
        assertEquals("Receiver Name", result.receiverName());
    }

    @Test
    void getCustodyContext_activeAdminAndInTransitAsset_returnsContext() throws Exception {
        Fixture fixture = new Fixture("ADMIN", "ACTIVE", true, "IN_TRANSIT");

        CustodyContextResponse result =
            fixture.dao.getCustodyContext(ASSET_ID, "admin-pk");

        assertNotNull(result);
        assertEquals("IN_TRANSIT", result.currentStatus());
    }

    @Test
    void getCustodyContext_senderRole_throwsSecurityExceptionBeforeAssetLookup() throws Exception {
        Fixture fixture = new Fixture("SENDER", "ACTIVE", true, "CREATED");

        SecurityException error = assertThrows(SecurityException.class,
            () -> fixture.dao.getCustodyContext(ASSET_ID, "sender-pk"));

        assertTrue(error.getMessage().contains("COURIER or ADMIN"));
        verify(fixture.connection, times(1)).prepareStatement(anyString());
    }

    @Test
    void getCustodyContext_suspendedCourier_throwsSecurityExceptionBeforeAssetLookup()
            throws Exception {
        Fixture fixture = new Fixture("COURIER", "SUSPENDED", true, "CREATED");

        SecurityException error = assertThrows(SecurityException.class,
            () -> fixture.dao.getCustodyContext(ASSET_ID, "courier-pk"));

        assertTrue(error.getMessage().contains("ACTIVE"));
        verify(fixture.connection, times(1)).prepareStatement(anyString());
    }

    @Test
    void getCustodyContext_deliveredAsset_throwsIllegalStateException() throws Exception {
        Fixture fixture = new Fixture("COURIER", "ACTIVE", true, "DELIVERED");

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> fixture.dao.getCustodyContext(ASSET_ID, "courier-pk"));

        assertTrue(error.getMessage().contains("DELIVERED"));
    }

    @Test
    void getCustodyContext_missingAsset_returnsNull() throws Exception {
        Fixture fixture = new Fixture("COURIER", "ACTIVE", false, null);

        assertNull(fixture.dao.getCustodyContext(MISSING_ASSET_ID, "courier-pk"));
    }

    private static class Fixture {
        private final Connection connection = mock(Connection.class);
        private final CustodyDAO dao;

        private Fixture(String role, String accountStatus, boolean assetExists,
                        String assetStatus) throws Exception {
            DataSource dataSource = mock(DataSource.class);
            when(dataSource.getConnection()).thenReturn(connection);
            when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
                String sql = invocation.getArgument(0);
                PreparedStatement statement = mock(PreparedStatement.class);
                ResultSet resultSet = mock(ResultSet.class);

                if (sql.contains("SELECT role, account_status")) {
                    when(resultSet.next()).thenReturn(true, false);
                    when(resultSet.getString("role")).thenReturn(role);
                    when(resultSet.getString("account_status")).thenReturn(accountStatus);
                } else {
                    when(resultSet.next()).thenReturn(assetExists, false);
                    when(resultSet.getString("asset_id")).thenReturn(ASSET_ID);
                    when(resultSet.getString("current_status")).thenReturn(assetStatus);
                    when(resultSet.getString("current_holder_public_key"))
                        .thenReturn("holder-pk");
                    when(resultSet.getString("holder_name")).thenReturn("Sender Name");
                    when(resultSet.getString("sender_name")).thenReturn("Sender Name");
                    when(resultSet.getString("receiver_name")).thenReturn("Receiver Name");
                }

                when(statement.executeQuery()).thenReturn(resultSet);
                return statement;
            });
            dao = new CustodyDAO(dataSource);
        }
    }
}
