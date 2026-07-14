package com.alice.service;

import com.alice.blockchain.CryptoUtil;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Locale;

/**
 * Secure local storage for the user's private key.
 *
 * The private key is encrypted using AES-256-GCM with a key derived from
 * the user's password (PBKDF2). This allows seamless auto-load on login
 * while keeping the key secure at rest.
 *
 * Account keys are stored under {@code ~/.alice/keys/}, using a SHA-256 digest
 * of the public key as the filename. The former singleton
 * {@code ~/.alice/keystore.dat} remains a read-only fallback and is copied to
 * the matching account slot after successful decryption and key-pair validation.
 */
public class KeyStoreService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH = 128;
    private static final int GCM_IV_LENGTH = 12;
    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int KEY_LENGTH = 256;
    private static final String KEYSTORE_FILENAME = "keystore.dat";
    private static final String ACCOUNT_KEYSTORE_DIRECTORY = "keys";
    private static final String ACCOUNT_KEYSTORE_SUFFIX = ".dat";
    private static final String ALICE_DIR = ".alice";

    private final Path legacyKeystorePath;
    private final Path accountKeystoreDirectory;
    private final SecureRandom random;

    public KeyStoreService() {
        this(getKeystorePath());
    }

    KeyStoreService(Path keystorePath) {
        this.legacyKeystorePath = keystorePath;
        Path parent = keystorePath.toAbsolutePath().getParent();
        if (parent == null) {
            throw new IllegalArgumentException("Keystore path must have a parent directory");
        }
        this.accountKeystoreDirectory = parent.resolve(ACCOUNT_KEYSTORE_DIRECTORY);
        this.random = new SecureRandom();
        ensureDirectoryExists(parent);
    }

    /**
     * Stores an account's private key encrypted with the provided password.
     *
     * @param publicKeyHex the account public key used to select its local slot
     * @param privateKeyHex the private key in hex format
     * @param password the user's password for encryption
     * @throws IOException if storage fails
     */
    public void storeKey(String publicKeyHex, String privateKeyHex, String password) throws IOException {
        writeEncrypted(accountPath(publicKeyHex), privateKeyHex, password);
    }

    /**
     * Writes the former singleton keystore format. Retained so older callers and
     * migration tests can create or manage the legacy file; application flows
     * should use {@link #storeKey(String, String, String)}.
     */
    @Deprecated
    public void storeKey(String privateKeyHex, String password) throws IOException {
        writeEncrypted(legacyKeystorePath, privateKeyHex, password);
    }

    private void writeEncrypted(Path destination, String privateKeyHex, String password)
            throws IOException {
        try {
            ensureDirectoryExists(destination.toAbsolutePath().getParent());
            byte[] salt = new byte[16];
            byte[] iv = new byte[GCM_IV_LENGTH];
            random.nextBytes(salt);
            random.nextBytes(iv);

            SecretKey key = deriveKey(password, salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH, iv));

            byte[] encrypted = cipher.doFinal(privateKeyHex.getBytes(StandardCharsets.UTF_8));

            // Format: [salt(16)] + [iv(12)] + [ciphertext]
            ByteBuffer buffer = ByteBuffer.allocate(salt.length + iv.length + encrypted.length);
            buffer.put(salt);
            buffer.put(iv);
            buffer.put(encrypted);

            Files.write(destination, buffer.array());
        } catch (Exception e) {
            throw new IOException("Failed to encrypt and store private key", e);
        }
    }

    /**
     * Loads and decrypts the private key for an account using the provided
     * password. If no account-specific key exists, the legacy singleton file is
     * tried. A legacy key is returned and migrated only when it cryptographically
     * matches {@code publicKeyHex}; the legacy file is retained as a safe backup.
     *
     * @param publicKeyHex the account public key used to select and validate the key
     * @param password the user's password for decryption
     * @return the decrypted private key in hex format, or null if no matching
     *         keystore exists
     * @throws IOException if decryption fails (wrong password or corrupted data)
     */
    public String loadKey(String publicKeyHex, String password) throws IOException {
        Path accountPath = accountPath(publicKeyHex);
        if (Files.exists(accountPath)) {
            return readEncrypted(accountPath, password);
        }
        if (!Files.exists(legacyKeystorePath)) {
            return null;
        }

        String legacyKey = readEncrypted(legacyKeystorePath, password);
        if (!CryptoUtil.keysMatch(legacyKey, publicKeyHex)) {
            return null;
        }

        migrateLegacyKey(accountPath);
        return legacyKey;
    }

    /**
     * Loads the former singleton keystore directly. Application flows should use
     * {@link #loadKey(String, String)} so keys are selected by account.
     */
    @Deprecated
    public String loadKey(String password) throws IOException {
        if (!Files.exists(legacyKeystorePath)) {
            return null;
        }
        return readEncrypted(legacyKeystorePath, password);
    }

    private String readEncrypted(Path source, String password) throws IOException {
        try {
            byte[] data = Files.readAllBytes(source);
            ByteBuffer buffer = ByteBuffer.wrap(data);

            byte[] salt = new byte[16];
            byte[] iv = new byte[GCM_IV_LENGTH];
            buffer.get(salt);
            buffer.get(iv);

            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);

            SecretKey key = deriveKey(password, salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH, iv));

            byte[] decrypted = cipher.doFinal(encrypted);
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IOException("Failed to decrypt private key (wrong password or corrupted keystore)", e);
        }
    }

    /**
     * Checks if a keystore file exists.
     */
    public boolean hasStoredKey(String publicKeyHex) {
        return Files.exists(accountPath(publicKeyHex)) || Files.exists(legacyKeystorePath);
    }

    /**
     * Checks whether the former singleton keystore exists.
     */
    @Deprecated
    public boolean hasStoredKey() {
        return Files.exists(legacyKeystorePath);
    }

    /**
     * Deletes the account-specific keystore file if it exists. The legacy
     * fallback is deliberately not removed by an account-scoped clear.
     */
    public void clearStoredKey(String publicKeyHex) throws IOException {
        Files.deleteIfExists(accountPath(publicKeyHex));
    }

    /**
     * Deletes the former singleton keystore file if it exists.
     */
    @Deprecated
    public void clearStoredKey() throws IOException {
        Files.deleteIfExists(legacyKeystorePath);
    }

    private SecretKey deriveKey(String password, byte[] salt) throws Exception {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH);
        SecretKey tmp = factory.generateSecret(spec);
        return new SecretKeySpec(tmp.getEncoded(), "AES");
    }

    private static Path getKeystorePath() {
        String home = System.getProperty("user.home");
        return Paths.get(home, ALICE_DIR, KEYSTORE_FILENAME);
    }

    private Path accountPath(String publicKeyHex) {
        if (publicKeyHex == null || publicKeyHex.isBlank()) {
            throw new IllegalArgumentException("Public key is required to select a keystore");
        }
        String normalizedPublicKey = publicKeyHex.trim().toLowerCase(Locale.ROOT);
        return accountKeystoreDirectory.resolve(
            CryptoUtil.sha256(normalizedPublicKey) + ACCOUNT_KEYSTORE_SUFFIX);
    }

    private void migrateLegacyKey(Path destination) {
        try {
            ensureDirectoryExists(destination.getParent());
            Files.copy(legacyKeystorePath, destination);
        } catch (IOException e) {
            // Migration is best-effort. The already-decrypted legacy key remains
            // usable for this session and the source file is never deleted.
        }
    }

    private void ensureDirectoryExists(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            // Directory creation failure is surfaced by the subsequent write.
        }
    }
}
