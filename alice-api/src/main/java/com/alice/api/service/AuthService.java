package com.alice.api.service;

import com.alice.api.db.UserDAO;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.model.User;
import com.alice.api.util.CryptoUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.sql.SQLException;

@Service
public class AuthService {

    @Autowired
    private UserDAO userDAO;

    public UserResponse login(String username, String password) throws SQLException {
        String hash = CryptoUtil.sha256(password);
        User user = userDAO.login(username, hash);
        if (user == null) return null;
        return toResponse(user);
    }

    public RegisterResponse register(String username, String password,
                                     String friendlyName, String role) throws SQLException {
        if (userDAO.usernameExists(username)) {
            throw new IllegalArgumentException("Username already taken.");
        }

        KeyPair keyPair       = CryptoUtil.generateKeyPair();
        String publicKeyHex   = CryptoUtil.publicKeyToHex(keyPair.getPublic());
        String privateKeyHex  = CryptoUtil.privateKeyToHex(keyPair.getPrivate());
        String passwordHash   = CryptoUtil.sha256(password);

        if (publicKeyHex.length() > 130) {
            publicKeyHex = publicKeyHex.substring(0, 130);
        }

        userDAO.register(publicKeyHex, username, passwordHash, friendlyName, role);

        return new RegisterResponse(
            new UserResponse(publicKeyHex, username, friendlyName, role),
            privateKeyHex
        );
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
            user.getPublicKey(),
            user.getUsername(),
            user.getFriendlyName(),
            user.getRole().name()
        );
    }
}
