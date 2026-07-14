package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.PrivateKey;

import static org.junit.jupiter.api.Assertions.*;

public class CryptoUtilTest {

    private KeyPair keyPair;
    private PrivateKey privateKey;
    private String publicKeyHex;

    @BeforeEach
    void setUp() {
        keyPair      = CryptoUtil.generateKeyPair();
        privateKey   = keyPair.getPrivate();
        publicKeyHex = CryptoUtil.publicKeyToHex(keyPair.getPublic());
    }

    // -- SHA-256 --------------------------------------------------------------

    @Test
    void sha256_knownVector_abc_matchesNistExpected() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            CryptoUtil.sha256("abc")
        );
    }

    @Test
    void sha256_emptyString_matchesKnownExpected() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            CryptoUtil.sha256("")
        );
    }

    @Test
    void sha256_sameInput_returnsSameOutputEveryTime() {
        String input = "determinism test";
        assertEquals(CryptoUtil.sha256(input), CryptoUtil.sha256(input));
    }

    @Test
    void sha256_differentInputs_produceDifferentHashes() {
        assertNotEquals(CryptoUtil.sha256("alice"), CryptoUtil.sha256("ALICE"));
    }

    @Test
    void sha256_output_is64LowercaseHexChars() {
        String hash = CryptoUtil.sha256("output format check");
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]{64}"), "Hash must be lowercase hex");
    }

    @Test
    void sha256_singleBitChange_producesCompletelyDifferentHash() {
        String h1 = CryptoUtil.sha256("Hello");
        String h2 = CryptoUtil.sha256("hello");
        assertNotEquals(h1, h2);
        // Avalanche: more than half the characters should differ
        long matching = 0;
        for (int i = 0; i < h1.length(); i++) if (h1.charAt(i) == h2.charAt(i)) matching++;
        assertTrue(matching < 32, "SHA-256 avalanche effect: fewer than 32 chars should match");
    }

    // -- Key pair generation ---------------------------------------------------

    @Test
    void generateKeyPair_returnsNonNullPublicAndPrivateKey() {
        assertNotNull(keyPair.getPublic());
        assertNotNull(keyPair.getPrivate());
    }

    @Test
    void generateKeyPair_consecutiveCalls_produceDifferentKeys() {
        KeyPair second = CryptoUtil.generateKeyPair();
        assertNotEquals(publicKeyHex, CryptoUtil.publicKeyToHex(second.getPublic()));
    }

    @Test
    void publicKeyToHex_output_isNonEmptyHexString() {
        assertFalse(publicKeyHex.isEmpty());
        assertTrue(publicKeyHex.matches("[0-9a-f]+"), "Public key hex must be lowercase hex");
    }

    // Pins schema column width: secp256r1 X.509 SubjectPublicKeyInfo DER = 91 bytes = 182 hex chars.
    // Users.public_key is VARCHAR(200) - widening this constant requires schema migration.
    @Test
    void publicKeyToHex_secp256r1_x509Der_hexLengthIs182() {
        assertEquals(182, publicKeyHex.length());
    }

    // -- Hex round-trips -------------------------------------------------------

    @Test
    void publicKeyToHex_hexToPublicKey_roundTrip_encodesAndDecodesIdentically() {
        String recovered = CryptoUtil.publicKeyToHex(CryptoUtil.hexToPublicKey(publicKeyHex));
        assertEquals(publicKeyHex, recovered);
    }

    @Test
    void privateKeyToHex_hexToPrivateKey_roundTrip_keyCanStillSign() {
        String privHex   = CryptoUtil.privateKeyToHex(privateKey);
        PrivateKey reloaded = CryptoUtil.hexToPrivateKey(privHex);
        String sig = CryptoUtil.sign("test payload", reloaded);
        assertTrue(CryptoUtil.verify("test payload", sig, publicKeyHex));
    }

    @Test
    void hexToPrivateKey_invalidHex_throwsRuntimeException() {
        assertThrows(RuntimeException.class, () -> CryptoUtil.hexToPrivateKey("notvalidhex!!"));
    }

    @Test
    void hexToPublicKey_invalidHex_throwsRuntimeException() {
        assertThrows(RuntimeException.class, () -> CryptoUtil.hexToPublicKey("notvalidhex!!"));
    }

    // -- Sign / Verify ---------------------------------------------------------

    @Test
    void sign_verify_roundTrip_returnsTrueWithMatchingKey() {
        String sig = CryptoUtil.sign("sign this", privateKey);
        assertTrue(CryptoUtil.verify("sign this", sig, publicKeyHex));
    }

    @Test
    void verify_tamperedData_returnsFalse() {
        String sig = CryptoUtil.sign("original data", privateKey);
        assertFalse(CryptoUtil.verify("tampered data", sig, publicKeyHex));
    }

    @Test
    void verify_wrongPublicKey_returnsFalse() {
        String sig = CryptoUtil.sign("payload", privateKey);
        String wrongPK = CryptoUtil.publicKeyToHex(CryptoUtil.generateKeyPair().getPublic());
        assertFalse(CryptoUtil.verify("payload", sig, wrongPK));
    }

    @Test
    void verify_truncatedSignature_returnsFalse() {
        String sig = CryptoUtil.sign("payload", privateKey);
        String truncated = sig.substring(0, sig.length() / 2);
        assertFalse(CryptoUtil.verify("payload", truncated, publicKeyHex));
    }

    @Test
    void verify_emptySignature_returnsFalse() {
        assertFalse(CryptoUtil.verify("payload", "", publicKeyHex));
    }

    @Test
    void sign_calledTwiceOnSameData_bothSignaturesVerify() {
        // ECDSA is non-deterministic: two signatures may differ but both must verify
        String sig1 = CryptoUtil.sign("same data", privateKey);
        String sig2 = CryptoUtil.sign("same data", privateKey);
        assertTrue(CryptoUtil.verify("same data", sig1, publicKeyHex));
        assertTrue(CryptoUtil.verify("same data", sig2, publicKeyHex));
    }

    @Test
    void verify_crossKeyPairs_signatureFromKeyA_doesNotVerifyWithKeyB() {
        KeyPair other = CryptoUtil.generateKeyPair();
        String sigFromOther = CryptoUtil.sign("payload", other.getPrivate());
        assertFalse(CryptoUtil.verify("payload", sigFromOther, publicKeyHex));
    }

    @Test
    void keysMatch_matchingPrivateAndPublicKey_returnsTrue() {
        assertTrue(CryptoUtil.keysMatch(
            CryptoUtil.privateKeyToHex(privateKey),
            publicKeyHex));
    }

    @Test
    void keysMatch_privateKeyFromDifferentPair_returnsFalse() {
        KeyPair other = CryptoUtil.generateKeyPair();
        assertFalse(CryptoUtil.keysMatch(
            CryptoUtil.privateKeyToHex(other.getPrivate()),
            publicKeyHex));
    }

    @Test
    void keysMatch_invalidKeyEncoding_returnsFalse() {
        assertFalse(CryptoUtil.keysMatch("not-a-private-key", publicKeyHex));
        assertFalse(CryptoUtil.keysMatch(CryptoUtil.privateKeyToHex(privateKey), "not-a-public-key"));
    }
}













