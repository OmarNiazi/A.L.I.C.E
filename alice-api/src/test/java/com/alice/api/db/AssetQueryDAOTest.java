package com.alice.api.db;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class AssetQueryDAOTest {

    @Test
    void checkAccess_courierRelationship_checksCurrentHolderAndBothLedgerSides() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement roleStatement = statementReturningRole("COURIER");
        PreparedStatement relationStatement = statementReturningRow(true);
        when(connection.prepareStatement(anyString()))
            .thenReturn(roleStatement, relationStatement);

        AssetQueryDAO dao = new AssetQueryDAO(mock(DataSource.class));
        assertDoesNotThrow(() -> dao.checkAccess(connection, "asset-id", "courier-pk"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection, org.mockito.Mockito.times(2)).prepareStatement(sql.capture());
        String relationshipSql = sql.getAllValues().get(1);
        assertTrue(relationshipSql.contains("current_holder_public_key = ?"));
        assertTrue(relationshipSql.contains("receiver_public_key = ?"));
    }

    @Test
    void checkAccess_unrelatedCourier_isRejected() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement roleStatement = statementReturningRole("COURIER");
        PreparedStatement relationStatement = statementReturningRow(false);
        when(connection.prepareStatement(anyString()))
            .thenReturn(roleStatement, relationStatement);

        AssetQueryDAO dao = new AssetQueryDAO(mock(DataSource.class));

        assertThrows(SecurityException.class,
            () -> dao.checkAccess(connection, "asset-id", "unrelated-pk"));
    }

    private PreparedStatement statementReturningRole(String role) throws Exception {
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getString("role")).thenReturn(role);
        when(resultSet.getString("account_status")).thenReturn("ACTIVE");
        when(statement.executeQuery()).thenReturn(resultSet);
        return statement;
    }

    private PreparedStatement statementReturningRow(boolean present) throws Exception {
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.next()).thenReturn(present, false);
        when(statement.executeQuery()).thenReturn(resultSet);
        return statement;
    }
}
