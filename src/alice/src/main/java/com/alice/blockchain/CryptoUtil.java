package com.alice.blockchain;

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

    public static String publicKeyToHex(PublicKey publicKey) {
        return HexFormat.of().formatHex(publicKey.getEncoded());
    }

    public static String privateKeyToHex(PrivateKey privateKey) {
        return HexFormat.of().formatHex(privateKey.getEncoded());
    }

    public static PrivateKey hexToPrivateKey(String hex) {
        try {
            byte[] bytes = HexFormat.of().parseHex(hex);
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(bytes);
            return KeyFactory.getInstance("EC").generatePrivate(spec);
        } catch (Exception e) {
            throw new RuntimeException("Failed to decode private key", e);
        }
    }

    public static PublicKey hexToPublicKey(String hex) {
        try {
            byte[] bytes = HexFormat.of().parseHex(hex);
            X509EncodedKeySpec spec = new X509EncodedKeySpec(bytes);
            return KeyFactory.getInstance("EC").generatePublic(spec);
        } catch (Exception e) {
            throw new RuntimeException("Failed to decode public key", e);
        }
    }

    public static String sign(String data, PrivateKey privateKey) {
        try {
            Signature signer = Signature.getInstance("SHA256withECDSA");
            signer.initSign(privateKey);
            signer.update(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(signer.sign());
        } catch (Exception e) {
            throw new RuntimeException("Signing failed", e);
        }
    }

    public static boolean verify(String data, String signatureHex, String publicKeyHex) {
        try {
            PublicKey pubKey = hexToPublicKey(publicKeyHex);
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(pubKey);
            verifier.update(data.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(HexFormat.of().parseHex(signatureHex));
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean keysMatch(String privateKeyHex, String publicKeyHex) {
        if (privateKeyHex == null || privateKeyHex.isBlank()
                || publicKeyHex == null || publicKeyHex.isBlank()) {
            return false;
        }
        try {
            String challenge = "A.L.I.C.E.|KEY_PAIR_VALIDATION";
            String signature = sign(challenge, hexToPrivateKey(privateKeyHex.trim()));
            return verify(challenge, signature, publicKeyHex.trim());
        } catch (RuntimeException e) {
            return false;
        }
    }
}













