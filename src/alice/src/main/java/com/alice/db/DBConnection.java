package com.alice.db;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class DBConnection {

    private static final String URL;
    private static Connection connection;

    static {
        try (InputStream in = DBConnection.class.getResourceAsStream("/config.properties")) {
            Properties props = new Properties();
            props.load(in);
            String host     = props.getProperty("db.host");
            String port     = props.getProperty("db.port");
            String name     = props.getProperty("db.name");
            String user     = props.getProperty("db.user");
            String password = props.getProperty("db.password");
            String encrypt  = props.getProperty("db.encrypt", "false");
            String trustServerCertificate =
                props.getProperty("db.trustServerCertificate", "false");
            URL = "jdbc:sqlserver://" + host + ":" + port + ";" +
                  "databaseName=" + name + ";" +
                  "user=" + user + ";" +
                  "password=" + password + ";" +
                  "encrypt=" + encrypt + ";" +
                  "trustServerCertificate=" + trustServerCertificate + ";";
        } catch (IOException e) {
            throw new ExceptionInInitializerError("config.properties not found on classpath: " + e.getMessage());
        }
    }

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













