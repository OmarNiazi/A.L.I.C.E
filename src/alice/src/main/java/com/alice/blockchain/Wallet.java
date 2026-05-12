package com.alice.blockchain;

import java.security.PrivateKey;

public class Wallet {

    private final String publicKeyHex;
    private PrivateKey privateKey;
    private boolean isBackedUp;

    // Used at registration - we have both keys in memory
    public Wallet(String publicKeyHex, PrivateKey privateKey) {
        this.publicKeyHex = publicKeyHex;
        this.privateKey   = privateKey;
        this.isBackedUp   = false;
    }

    // Used at login - public key loaded from DB, private key provided later for signing
    public Wallet(String publicKeyHex) {
        this.publicKeyHex = publicKeyHex;
        this.isBackedUp   = true;
    }

    // Load private key from the .txt file the user saved at registration
    public void loadPrivateKey(String privateKeyHex) {
        this.privateKey = CryptoUtil.hexToPrivateKey(privateKeyHex);
    }

    public boolean hasPrivateKey() {
        return privateKey != null;
    }

    public String sign(String data) {
        if (privateKey == null) throw new IllegalStateException("Private key not loaded - call loadPrivateKey() first");
        return CryptoUtil.sign(data, privateKey);
    }

    public String getPublicKey()       { return publicKeyHex; }
    public boolean isBackedUp()        { return isBackedUp; }
    public void setBackedUp(boolean b) { this.isBackedUp = b; }
}














