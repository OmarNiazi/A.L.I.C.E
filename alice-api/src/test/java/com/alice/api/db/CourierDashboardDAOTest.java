package com.alice.api.db;

import com.alice.api.dto.CourierDashboardResponse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@Tag("unit")
class CourierDashboardDAOTest {

    @Test
    void getDashboard_createdPickup_isReturnedAlongsideHeldPackages() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        List<String> preparedSql = new ArrayList<>();
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            preparedSql.add(sql);
            PreparedStatement statement = mock(PreparedStatement.class);
            ResultSet resultSet = resultSetFor(sql);
            when(statement.executeQuery()).thenReturn(resultSet);
            return statement;
        });

        CourierDashboardResponse result =
            new CourierDashboardDAO(dataSource).getDashboard("courier-pk");

        assertEquals(1, result.pickupReadyCount());
        assertEquals(2, result.recentPackages().size());
        assertTrue(result.recentPackages().stream()
            .anyMatch(row -> "pickup-asset".equals(row.assetId())
                && "CREATED".equals(row.currentStatus())));
        assertTrue(result.recentPackages().stream()
            .anyMatch(row -> "held-asset".equals(row.assetId())
                && "IN_TRANSIT".equals(row.currentStatus())));
        assertTrue(preparedSql.stream().anyMatch(sql ->
            sql.contains("OR sa.current_status = 'CREATED'")));
    }

    private ResultSet resultSetFor(String sql) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        if (sql.contains("SELECT role, account_status FROM dbo.Users")) {
            when(rs.next()).thenReturn(true, false);
            when(rs.getString("role")).thenReturn("COURIER");
            when(rs.getString("account_status")).thenReturn("ACTIVE");
        } else if (sql.contains("SELECT TOP (20)")) {
            when(rs.next()).thenReturn(true, true, false);
            when(rs.getString("asset_id")).thenReturn("pickup-asset", "held-asset");
            when(rs.getString("sender_name")).thenReturn("Sender One", "Sender Two");
            when(rs.getString("receiver_name")).thenReturn("Receiver One", "Receiver Two");
            when(rs.getString("current_status")).thenReturn("CREATED", "IN_TRANSIT");
            when(rs.getTimestamp("last_updated"))
                .thenReturn(new Timestamp(2000L), new Timestamp(1000L));
            when(rs.getInt("block_height")).thenReturn(7, 6);
        } else if (sql.contains("SELECT TOP (1)") && sql.contains("is_damaged = 1")) {
            when(rs.next()).thenReturn(false);
        } else {
            when(rs.next()).thenReturn(true, false);
            if (sql.contains("current_status = 'CREATED'")) {
                when(rs.getInt(1)).thenReturn(1);
            } else if (sql.contains("current_holder_public_key = ?")
                    && sql.contains("IN ('IN_TRANSIT', 'DAMAGED')")) {
                when(rs.getInt(1)).thenReturn(1);
            } else if (sql.contains("dbo.CustodyRecord")) {
                when(rs.getInt(1)).thenReturn(4);
            } else {
                when(rs.getInt(1)).thenReturn(0);
            }
        }
        return rs;
    }
}
