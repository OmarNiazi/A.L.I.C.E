package com.alice.api.util;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.HexFormat;

public class CryptoUtil {

    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 failed", e);
        }
    }

    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
            gen.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
            return gen.generateKeyPair();
        } catch (Exception e) {
            throw new RuntimeException("Key pair generation failed", e);
        }
    }

    public static String publicKeyToHex(PublicKey key) {
        return HexFormat.of().formatHex(key.getEncoded());
    }

    public static String privateKeyToHex(PrivateKey key) {
        return HexFormat.of().formatHex(key.getEncoded());
    }
}
