package com.alice.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

    private static final String URL =
        "jdbc:sqlserver://localhost\\SQLEXPRESS:1433;" +
        "databaseName=ALICE_Database;" +
        "user=alice_app;" +
        "password=REPLACE_WITH_LOCAL_PASSWORD;" +
        "encrypt=false;";

    private static Connection connection;

    public static Connection get() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = DriverManager.getConnection(URL);
        }
        return connection;
    }

    public static void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
