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

    public static PublicKey hexToPublicKey(String hex) {
        try {
            byte[] bytes = HexFormat.of().parseHex(hex);
            return KeyFactory.getInstance("EC")
                .generatePublic(new X509EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("Public key is not valid secp256r1 X.509 hex", e);
        }
    }

    public static boolean verify(String payload, String signatureHex, String publicKeyHex) {
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(hexToPublicKey(publicKeyHex));
            verifier.update(payload.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(HexFormat.of().parseHex(signatureHex));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Binds request fields to the exact client-signed canonical payload and signer.
     */
    public static void validateSignedPayload(String canonicalPayload, String suppliedPayload,
                                             String signatureHex, String signerPublicKeyHex) {
        if (!canonicalPayload.equals(suppliedPayload)) {
            throw new IllegalArgumentException(
                "Signed payload does not match the request fields");
        }
        if (!verify(suppliedPayload, signatureHex, signerPublicKeyHex)) {
            throw new SecurityException("Transaction signature verification failed");
        }
    }
}
