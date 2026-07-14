package com.alice.api.util;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("unit")
class CryptoUtilTest {

    @Test
    void verify_matchingSignature_returnsTrue() throws Exception {
        KeyPair pair = CryptoUtil.generateKeyPair();
        String payload = "DELIVERY|asset|receiver|DELIVERED|1000";

        assertTrue(CryptoUtil.verify(
            payload, sign(payload, pair), CryptoUtil.publicKeyToHex(pair.getPublic())));
    }

    @Test
    void verify_tamperedPayloadOrWrongKey_returnsFalse() throws Exception {
        KeyPair signer = CryptoUtil.generateKeyPair();
        KeyPair other = CryptoUtil.generateKeyPair();
        String signature = sign("original", signer);

        assertFalse(CryptoUtil.verify(
            "tampered", signature, CryptoUtil.publicKeyToHex(signer.getPublic())));
        assertFalse(CryptoUtil.verify(
            "original", signature, CryptoUtil.publicKeyToHex(other.getPublic())));
    }

    @Test
    void validateSignedPayload_matchingFieldsAndSigner_isAllowed() throws Exception {
        KeyPair pair = CryptoUtil.generateKeyPair();
        String payload = "CUSTODY_TRANSFER|asset|from|to|1000";

        assertDoesNotThrow(() -> CryptoUtil.validateSignedPayload(
            payload, payload, sign(payload, pair),
            CryptoUtil.publicKeyToHex(pair.getPublic())));
    }

    @Test
    void validateSignedPayload_fieldMismatch_isBadRequest() throws Exception {
        KeyPair pair = CryptoUtil.generateKeyPair();
        assertThrows(IllegalArgumentException.class,
            () -> CryptoUtil.validateSignedPayload(
                "expected", "supplied", sign("supplied", pair),
                CryptoUtil.publicKeyToHex(pair.getPublic())));
    }

    @Test
    void validateSignedPayload_invalidSignature_isForbidden() {
        KeyPair pair = CryptoUtil.generateKeyPair();
        assertThrows(SecurityException.class,
            () -> CryptoUtil.validateSignedPayload(
                "payload", "payload", "00",
                CryptoUtil.publicKeyToHex(pair.getPublic())));
    }

    private String sign(String payload, KeyPair pair) throws Exception {
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(pair.getPrivate());
        signer.update(payload.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(signer.sign());
    }
}
