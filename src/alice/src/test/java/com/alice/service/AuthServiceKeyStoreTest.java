package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceKeyStoreTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearSession() {
        AuthService.logout();
    }

    @Test
    void registerAndLogin_twoAccounts_coexistAndLoadTheirOwnKeys() throws Exception {
        Account sender = account("sender", "sender-pass", "Sender", "SENDER");
        Account courier = account("courier", "courier-pass", "Courier", "COURIER");
        AuthService service = serviceFor(sender, courier);

        service.register(sender.username(), sender.password(), sender.friendlyName(), sender.role());
        service.register(courier.username(), courier.password(), courier.friendlyName(), courier.role());

        AuthService.logout();
        service.login(sender.username(), sender.password());
        assertEquals(sender.privateKey(), AuthService.getCurrentPrivateKey());

        AuthService.logout();
        service.login(courier.username(), courier.password());
        assertEquals(courier.privateKey(), AuthService.getCurrentPrivateKey());
        assertEquals(2, accountFileCount());
    }

    @Test
    void manualSave_targetsLoggedInAccountAndRejectsAnotherAccountsKey() throws Exception {
        Account sender = account("sender", "sender-pass", "Sender", "SENDER");
        Account receiver = account("receiver", "receiver-pass", "Receiver", "RECEIVER");
        AuthService service = serviceFor(sender, receiver);

        service.login(sender.username(), sender.password());
        assertNull(AuthService.getCurrentPrivateKey());
        assertThrows(IllegalArgumentException.class,
            () -> service.savePrivateKeyToStore(receiver.privateKey(), sender.password()));
        service.savePrivateKeyToStore(sender.privateKey(), sender.password());

        AuthService.logout();
        service.login(receiver.username(), receiver.password());
        assertNull(AuthService.getCurrentPrivateKey());
        service.savePrivateKeyToStore(receiver.privateKey(), receiver.password());

        AuthService.logout();
        service.login(sender.username(), sender.password());
        assertEquals(sender.privateKey(), AuthService.getCurrentPrivateKey());

        AuthService.logout();
        service.login(receiver.username(), receiver.password());
        assertEquals(receiver.privateKey(), AuthService.getCurrentPrivateKey());
        assertEquals(2, accountFileCount());
    }

    @Test
    @SuppressWarnings("deprecation")
    void login_legacySingletonKey_matchesAccountAndMigratesWithoutDeletingSource()
            throws Exception {
        Account sender = account("sender", "shared-pass", "Sender", "SENDER");
        Path legacyPath = tempDir.resolve("keystore.dat");
        KeyStoreService keyStore = new KeyStoreService(legacyPath);
        keyStore.storeKey(sender.privateKey(), sender.password());
        AuthService service = new AuthService(new FakeApiClient(sender), keyStore);

        service.login(sender.username(), sender.password());

        assertEquals(sender.privateKey(), AuthService.getCurrentPrivateKey());
        assertTrue(Files.exists(legacyPath));
        assertEquals(1, accountFileCount());
    }

    @Test
    @SuppressWarnings("deprecation")
    void login_legacySingletonKeyForAnotherAccount_isNotMigratedOrLoaded()
            throws Exception {
        Account sender = account("sender", "shared-pass", "Sender", "SENDER");
        Account receiver = account("receiver", "shared-pass", "Receiver", "RECEIVER");
        KeyStoreService keyStore = new KeyStoreService(tempDir.resolve("keystore.dat"));
        keyStore.storeKey(sender.privateKey(), sender.password());
        AuthService service = new AuthService(new FakeApiClient(sender, receiver), keyStore);

        service.login(receiver.username(), receiver.password());

        assertNull(AuthService.getCurrentPrivateKey());
        assertFalse(Files.exists(tempDir.resolve("keys")));
    }

    private AuthService serviceFor(Account... accounts) {
        return new AuthService(
            new FakeApiClient(accounts),
            new KeyStoreService(tempDir.resolve("keystore.dat")));
    }

    private long accountFileCount() throws IOException {
        Path directory = tempDir.resolve("keys");
        if (!Files.exists(directory)) {
            return 0;
        }
        try (var paths = Files.list(directory)) {
            return paths.filter(Files::isRegularFile).count();
        }
    }

    private static Account account(String username, String password,
                                   String friendlyName, String role) {
        KeyPair pair = CryptoUtil.generateKeyPair();
        return new Account(
            username,
            password,
            friendlyName,
            role,
            CryptoUtil.publicKeyToHex(pair.getPublic()),
            CryptoUtil.privateKeyToHex(pair.getPrivate()));
    }

    private record Account(
        String username,
        String password,
        String friendlyName,
        String role,
        String publicKey,
        String privateKey
    ) {}

    private static final class FakeApiClient extends ApiClient {
        private final Map<String, Account> accounts = new HashMap<>();

        private FakeApiClient(Account... accounts) {
            super("http://localhost");
            for (Account account : accounts) {
                this.accounts.put(account.username(), account);
            }
        }

        @Override
        public LoginResult login(String username, String password) {
            Account account = accounts.get(username);
            if (account == null || !account.password().equals(password)) {
                return null;
            }
            return new LoginResult(
                account.publicKey(),
                account.username(),
                account.friendlyName(),
                account.role(),
                "token-" + account.username(),
                Long.MAX_VALUE);
        }

        @Override
        public RegisterResult register(String username, String password,
                                       String friendlyName, String role) {
            Account account = accounts.get(username);
            if (account == null) {
                throw new IllegalArgumentException("Unknown fake account");
            }
            return new RegisterResult(
                account.publicKey(),
                account.username(),
                account.friendlyName(),
                account.role(),
                account.privateKey(),
                "token-" + account.username(),
                Long.MAX_VALUE);
        }

        @Override
        public CompletableFuture<Void> logoutAsync() {
            return CompletableFuture.completedFuture(null);
        }
    }
}
