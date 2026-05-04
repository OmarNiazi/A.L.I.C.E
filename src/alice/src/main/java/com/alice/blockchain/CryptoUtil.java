package com.alice.blockchain;

import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.util.HexFormat;

public class CryptoUtil {

    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes("UTF-8"));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 failed", e);
        }
    }

    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
            gen.initialize(new ECGenParameterSpec("secp256k1"), new SecureRandom());
            return gen.generateKeyPair();
        } catch (Exception e) {
            throw new RuntimeException("Key pair generation failed", e);
        }
    }

    public static String publicKeyToHex(PublicKey publicKey) {
        return HexFormat.of().formatHex(publicKey.getEncoded());
    }

    public static String privateKeyToHex(PrivateKey privateKey) {
        return HexFormat.of().formatHex(privateKey.getEncoded());
    }
}
