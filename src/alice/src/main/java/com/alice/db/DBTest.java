package com.alice.db;

import java.sql.Connection;

public class DBTest {
    public static void main(String[] args) {
        try {
            Connection conn = DBConnection.get();
            System.out.println("Connected to ALICE_Database successfully!");
            System.out.println("Server: " + conn.getMetaData().getURL());
            DBConnection.close();
        } catch (Exception e) {
            System.out.println("Connection failed: " + e.getMessage());
        }
    }
}














