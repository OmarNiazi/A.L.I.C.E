package com.alice.service;

import com.alice.blockchain.CryptoUtil;
import com.alice.db.UserDAO;
import com.alice.model.User;

import java.security.KeyPair;
import java.sql.SQLException;

public class AuthService {

    private static User currentUser;
    private static String currentPrivateKeyHex;

    private final UserDAO userDAO = new UserDAO();

    public User login(String username, String password) throws SQLException {
        String hash = CryptoUtil.sha256(password);
        User user = userDAO.login(username, hash);
        if (user != null) {
            currentUser = user;
        }
        return user;
    }

    public User register(String username, String password,
                         String friendlyName, String role) throws SQLException {
        if (userDAO.usernameExists(username)) {
            throw new IllegalArgumentException("Username already taken.");
        }

        KeyPair keyPair = CryptoUtil.generateKeyPair();
        String publicKeyHex  = CryptoUtil.publicKeyToHex(keyPair.getPublic());
        String privateKeyHex = CryptoUtil.privateKeyToHex(keyPair.getPrivate());
        String passwordHash  = CryptoUtil.sha256(password);

        // Truncate public key to fit VARCHAR(130) in DB
        if (publicKeyHex.length() > 130) {
            publicKeyHex = publicKeyHex.substring(0, 130);
        }

        userDAO.register(publicKeyHex, username, passwordHash, friendlyName, role);

        currentPrivateKeyHex = privateKeyHex;
        currentUser = new User(publicKeyHex, username, friendlyName, User.Role.valueOf(role));

        return currentUser;
    }

    public static User getCurrentUser()          { return currentUser; }
    public static String getCurrentPrivateKey()  { return currentPrivateKeyHex; }
    public static void logout()                  { currentUser = null; currentPrivateKeyHex = null; }
}
