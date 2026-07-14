package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.api.BearerTokenStore;
import com.alice.blockchain.CryptoUtil;
import com.alice.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AuthServiceRegistrationTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearSession() {
        AuthService.logout();
    }

    @Test
    void register_localKeyStoreFailure_preservesOneTimeKeyAndUser() throws Exception {
        KeyPair pair = CryptoUtil.generateKeyPair();
        String publicKey = CryptoUtil.publicKeyToHex(pair.getPublic());
        String privateKey = CryptoUtil.privateKeyToHex(pair.getPrivate());
        ApiClient api = new ApiClient() {
            @Override
            public RegisterResult register(String username, String password,
                                           String friendlyName, String role) {
                return new RegisterResult(
                    publicKey, username, friendlyName, role, privateKey,
                    "registration-token", 4_102_444_800L);
            }

            @Override
            public CompletableFuture<Void> logoutAsync() {
                return CompletableFuture.completedFuture(null);
            }
        };
        KeyStoreService failingStore = new KeyStoreService(tempDir.resolve("keystore.dat")) {
            @Override
            public void storeKey(String publicKeyHex, String privateKeyHex,
                                 String password) throws IOException {
                throw new IOException("disk unavailable");
            }
        };
        AuthService service = new AuthService(api, failingStore);

        User user = service.register("receiver", "password", "Receiver", "RECEIVER");

        assertEquals("receiver", user.getUsername());
        assertEquals(privateKey, AuthService.getCurrentPrivateKey());
        assertEquals(4_102_444_800L, BearerTokenStore.expiresAtEpochSeconds());
        assertNotNull(service.getLastRegistrationWarning());
    }
}
