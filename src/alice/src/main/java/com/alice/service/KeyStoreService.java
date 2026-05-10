package com.alice.service;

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

/**
 * Secure local storage for the user's private key.
 *
 * The private key is encrypted using AES-256-GCM with a key derived from
 * the user's password (PBKDF2). This allows seamless auto-load on login
 * while keeping the key secure at rest.
 *
 * Storage: ~/.alice/keystore.dat (or %USERPROFILE%\.alice\keystore.dat on Windows)
 */
public class KeyStoreService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH = 128;
    private static final int GCM_IV_LENGTH = 12;
    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int KEY_LENGTH = 256;
    private static final String KEYSTORE_FILENAME = "keystore.dat";
    private static final String ALICE_DIR = ".alice";

    private final Path keystorePath;
    private final SecureRandom random;

    public KeyStoreService() {
        this.keystorePath = getKeystorePath();
        this.random = new SecureRandom();
        ensureDirectoryExists();
    }

    /**
     * Stores the private key encrypted with the provided password.
     *
     * @param privateKeyHex the private key in hex format
     * @param password the user's password for encryption
     * @throws IOException if storage fails
     */
    public void storeKey(String privateKeyHex, String password) throws IOException {
        try {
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

            Files.write(keystorePath, buffer.array());
        } catch (Exception e) {
            throw new IOException("Failed to encrypt and store private key", e);
        }
    }

    /**
     * Loads and decrypts the private key using the provided password.
     *
     * @param password the user's password for decryption
     * @return the decrypted private key in hex format, or null if no keystore exists
     * @throws IOException if decryption fails (wrong password or corrupted data)
     */
    public String loadKey(String password) throws IOException {
        if (!Files.exists(keystorePath)) {
            return null;
        }

        try {
            byte[] data = Files.readAllBytes(keystorePath);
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
    public boolean hasStoredKey() {
        return Files.exists(keystorePath);
    }

    /**
     * Deletes the keystore file if it exists.
     */
    public void clearStoredKey() throws IOException {
        if (Files.exists(keystorePath)) {
            Files.delete(keystorePath);
        }
    }

    private SecretKey deriveKey(String password, byte[] salt) throws Exception {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH);
        SecretKey tmp = factory.generateSecret(spec);
        return new SecretKeySpec(tmp.getEncoded(), "AES");
    }

    private Path getKeystorePath() {
        String home = System.getProperty("user.home");
        return Paths.get(home, ALICE_DIR, KEYSTORE_FILENAME);
    }

    private void ensureDirectoryExists() {
        try {
            Path dir = keystorePath.getParent();
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
            }
        } catch (IOException e) {
            // Directory creation failed - will fail later when trying to write
        }
    }
}
