package com.alice.blockchain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;

import static org.junit.jupiter.api.Assertions.*;

public class WalletTest {

    private KeyPair keyPair;
    private String  publicKeyHex;
    private String  privateKeyHex;

    @BeforeEach
    void setUp() {
        keyPair       = CryptoUtil.generateKeyPair();
        publicKeyHex  = CryptoUtil.publicKeyToHex(keyPair.getPublic());
        privateKeyHex = CryptoUtil.privateKeyToHex(keyPair.getPrivate());
    }

    // -- Construction ---------------------------------------------------------

    @Test
    void wallet_createdWithKeyPair_hasPrivateKey() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        assertTrue(wallet.hasPrivateKey());
    }

    @Test
    void wallet_createdWithPublicKeyOnly_hasNoPrivateKey() {
        Wallet wallet = new Wallet(publicKeyHex);
        assertFalse(wallet.hasPrivateKey());
    }

    @Test
    void wallet_createdWithKeyPair_getPublicKeyMatchesInput() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        assertEquals(publicKeyHex, wallet.getPublicKey());
    }

    @Test
    void wallet_createdWithPublicKeyOnly_getPublicKeyMatchesInput() {
        Wallet wallet = new Wallet(publicKeyHex);
        assertEquals(publicKeyHex, wallet.getPublicKey());
    }

    @Test
    void wallet_createdWithKeyPair_isBackedUpIsFalseByDefault() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        assertFalse(wallet.isBackedUp());
    }

    @Test
    void wallet_createdWithPublicKeyOnly_isBackedUpIsTrueByDefault() {
        Wallet wallet = new Wallet(publicKeyHex);
        assertTrue(wallet.isBackedUp());
    }

    // -- setBackedUp -----------------------------------------------------------

    @Test
    void setBackedUp_true_isBackedUpReturnsTrue() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        wallet.setBackedUp(true);
        assertTrue(wallet.isBackedUp());
    }

    @Test
    void setBackedUp_false_isBackedUpReturnsFalse() {
        Wallet wallet = new Wallet(publicKeyHex);
        wallet.setBackedUp(false);
        assertFalse(wallet.isBackedUp());
    }

    // -- loadPrivateKey --------------------------------------------------------

    @Test
    void loadPrivateKey_validHex_hasPrivateKeyBecomesTrue() {
        Wallet wallet = new Wallet(publicKeyHex);
        assertFalse(wallet.hasPrivateKey());
        wallet.loadPrivateKey(privateKeyHex);
        assertTrue(wallet.hasPrivateKey());
    }

    @Test
    void loadPrivateKey_invalidHex_throwsRuntimeException() {
        Wallet wallet = new Wallet(publicKeyHex);
        assertThrows(RuntimeException.class, () -> wallet.loadPrivateKey("badhex!!"));
    }

    // -- sign -----------------------------------------------------------------

    @Test
    void sign_withoutPrivateKey_throwsIllegalStateException() {
        Wallet wallet = new Wallet(publicKeyHex);
        assertThrows(IllegalStateException.class, () -> wallet.sign("some data"));
    }

    @Test
    void sign_withKeyPairConstructor_signatureVerifies() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        String sig = wallet.sign("transaction payload");
        assertTrue(CryptoUtil.verify("transaction payload", sig, publicKeyHex));
    }

    @Test
    void sign_afterLoadPrivateKey_signatureVerifies() {
        Wallet wallet = new Wallet(publicKeyHex);
        wallet.loadPrivateKey(privateKeyHex);
        String sig = wallet.sign("transaction payload");
        assertTrue(CryptoUtil.verify("transaction payload", sig, publicKeyHex));
    }

    @Test
    void sign_signatureDoesNotVerifyWithWrongPublicKey() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        String sig = wallet.sign("payload");
        String wrongPK = CryptoUtil.publicKeyToHex(CryptoUtil.generateKeyPair().getPublic());
        assertFalse(CryptoUtil.verify("payload", sig, wrongPK));
    }

    @Test
    void sign_signatureDoesNotVerifyWithTamperedData() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        String sig = wallet.sign("original");
        assertFalse(CryptoUtil.verify("tampered", sig, publicKeyHex));
    }

    @Test
    void sign_calledTwice_bothSignaturesVerify() {
        Wallet wallet = new Wallet(publicKeyHex, keyPair.getPrivate());
        String sig1 = wallet.sign("data");
        String sig2 = wallet.sign("data");
        assertTrue(CryptoUtil.verify("data", sig1, publicKeyHex));
        assertTrue(CryptoUtil.verify("data", sig2, publicKeyHex));
    }
}














