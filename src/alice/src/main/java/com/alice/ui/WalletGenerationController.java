package com.alice.ui;

import com.alice.blockchain.CryptoUtil;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Pane;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.PrintWriter;
import java.security.KeyPair;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class WalletGenerationController {

    @FXML private VBox mainContainer;
    @FXML private Pane menuDropdown;
    @FXML private Label statusLabel;
    @FXML private VBox keyGenerationArea;
    @FXML private VBox keysDisplayArea;
    @FXML private Label publicKeyLabel;
    @FXML private Label privateKeyLabel;
    @FXML private Button revealButton;
    @FXML private Button generateButton;
    @FXML private CheckBox backupCheckbox;
    @FXML private Button confirmButton;
    @FXML private Label countdownLabel;
    @FXML private Label copyFeedback;

    private String fullPrivateKey;
    private Timeline countdownTimeline;
    private int remainingSeconds;

    @FXML
    public void initialize() {
        keysDisplayArea.setVisible(false);
        keysDisplayArea.setManaged(false);
        confirmButton.setDisable(true);
        menuDropdown.setVisible(false);
        
        backupCheckbox.selectedProperty().addListener((obs, oldVal, newVal) -> {
            confirmButton.setDisable(!newVal || fullPrivateKey == null);
        });
    }

    @FXML
    private void toggleMenu() {
        menuDropdown.setVisible(!menuDropdown.isVisible());
    }

    @FXML
    private void generateWallet() {
        generateButton.setDisable(true);
        statusLabel.setText("GENERATING...");
        // Simulate animation delay
        Timeline timeline = new Timeline(new KeyFrame(Duration.seconds(1.5), e -> {
            KeyPair kp = CryptoUtil.generateKeyPair();
            String pubKey = CryptoUtil.publicKeyToHex(kp.getPublic());
            fullPrivateKey = CryptoUtil.privateKeyToHex(kp.getPrivate());

            publicKeyLabel.setText(pubKey);
            privateKeyLabel.setText("------------------------------------");
            
            keyGenerationArea.setVisible(false);
            keyGenerationArea.setManaged(false);
            keysDisplayArea.setVisible(true);
            keysDisplayArea.setManaged(true);
            
            statusLabel.setText("WALLET GENERATED");
        }));
        timeline.play();
    }

    @FXML
    private void copyPublicKey() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(publicKeyLabel.getText());
        clipboard.setContent(content);
        
        showCopyFeedback();
    }

    private void showCopyFeedback() {
        copyFeedback.setOpacity(1.0);
        Timeline fade = new Timeline(new KeyFrame(Duration.seconds(1), e -> copyFeedback.setOpacity(0)));
        fade.play();
    }

    @FXML
    private void revealPrivateKey() {
        if (fullPrivateKey == null) return;
        
        privateKeyLabel.setText(fullPrivateKey);
        privateKeyLabel.getStyleClass().add("revealed-key");
        revealButton.setDisable(true);
        
        remainingSeconds = 10;
        countdownLabel.setText("AUTO-HIDE IN " + remainingSeconds + "s");
        
        if (countdownTimeline != null) countdownTimeline.stop();
        
        countdownTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            remainingSeconds--;
            if (remainingSeconds <= 0) {
                hidePrivateKey();
            } else {
                countdownLabel.setText("AUTO-HIDE IN " + remainingSeconds + "s");
            }
        }));
        countdownTimeline.setCycleCount(10);
        countdownTimeline.play();
    }

    private void hidePrivateKey() {
        privateKeyLabel.setText("------------------------------------");
        privateKeyLabel.getStyleClass().remove("revealed-key");
        revealButton.setDisable(false);
        countdownLabel.setText("");
        if (countdownTimeline != null) countdownTimeline.stop();
    }

    @FXML
    private void downloadKey() {
        if (fullPrivateKey == null) return;
        
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Save Private Key");
        fileChooser.setInitialFileName("alice_private_key.txt");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text Files", "*.txt"));
        
        File file = fileChooser.showSaveDialog(App.getStage());
        if (file != null) {
            try (PrintWriter writer = new PrintWriter(file)) {
                writer.println("A.L.I.C.E. PRIVATE KEY - KEEP SECRET");
                writer.println("Generated: " + java.time.LocalDateTime.now());
                writer.println("------------------------------------");
                writer.println(fullPrivateKey);
                writer.println("------------------------------------");
                writer.println("Public Key: " + publicKeyLabel.getText());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @FXML
    private void confirmAndProceed() {
        try {
            App.loadScene("login.fxml");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    // Placeholder for menu items
    @FXML private void navUC01() { toggleMenu(); }
    @FXML private void navUC02() { navigateTo("login.fxml"); }
    @FXML private void navComingSoon() { 
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "COMING SOON");
        alert.showAndWait();
    }
    
    private void navigateTo(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}














