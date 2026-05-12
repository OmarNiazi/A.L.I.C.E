package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.ShipmentService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class ShipmentController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label statusWalletLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    @FXML private TextField receiverPkField;
    @FXML private TextField descriptionField;
    @FXML private TextField referenceField;
    @FXML private TextField weightField;
    @FXML private TextField dimensionsField;
    @FXML private ComboBox<String> fragilityCombo;
    @FXML private TextField valueField;
    @FXML private TextArea notesArea;

    @FXML private Label previewAssetIdLabel;
    @FXML private Label previewSenderPkLabel;
    @FXML private Label previewReceiverPkLabel;
    @FXML private Label previewTimestampLabel;
    @FXML private Label previewSignatureLabel;

    private final ApiClient apiClient = new ApiClient();
    private final ShipmentService shipmentService = new ShipmentService(apiClient);

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user != null) {
            userNameLabel.setText(user.getFriendlyName());
            userInitialsLabel.setText(initials(user));
            statusWalletLabel.setText(truncatePk(user.getPublicKey()));
            statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());

            previewSenderPkLabel.setText(truncatePk(user.getPublicKey()));
        }

        fragilityCombo.getItems().addAll("STANDARD", "FRAGILE", "HIGHLY FRAGILE", "SENSITIVE");
        fragilityCombo.setValue("STANDARD");

        // Real-time receiver PK preview
        receiverPkField.textProperty().addListener((obs, old, val) -> {
            if (val == null || val.isBlank()) {
                previewReceiverPkLabel.setText("- required -");
                previewReceiverPkLabel.setStyle("-fx-text-fill: -alice-bad;");
            } else {
                previewReceiverPkLabel.setText(truncatePk(val));
                previewReceiverPkLabel.setStyle("-fx-text-fill: -alice-ink;");
            }
        });

        // Date/Time updater
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        Platform.runLater(() -> {
            dateTimeLabel.setText(LocalDateTime.now().format(dtf));
        });
    }

    @FXML
    public void onSignAndInitiate() {
        String receiverPk = receiverPkField.getText().trim();
        if (receiverPk.isEmpty()) {
            showAlert("Input Required", "Please specify a receiver public key.");
            return;
        }

        String description = descriptionField.getText().trim();
        if (description.isEmpty()) {
            showAlert("Input Required", "Please provide a brief description of the asset.");
            return;
        }

        // Build metadata JSON
        String metadataJson = String.format(
            "{\"description\":\"%s\", \"reference\":\"%s\", \"weight\":\"%s\", \"dimensions\":\"%s\", \"fragility\":\"%s\", \"value\":\"%s\", \"notes\":\"%s\"}",
            description, referenceField.getText(), weightField.getText(), dimensionsField.getText(),
            fragilityCombo.getValue(), valueField.getText(), notesArea.getText().replace("\"", "\\\"")
        );

        String privKey = AuthService.getCurrentPrivateKey();
        if (privKey != null && !privKey.isBlank()) {
            performInitiate(receiverPk, metadataJson, privKey);
        } else {
            TextInputDialog dialog = new TextInputDialog();
            dialog.setTitle("Sign Genesis Transaction");
            dialog.setHeaderText("Enter your Private Key (Hex) to authorize the GENESIS transaction.");
            dialog.setContentText("Private Key:");
            dialog.showAndWait().ifPresent(pk -> performInitiate(receiverPk, metadataJson, pk));
        }
    }

    private void performInitiate(String receiverPk, String metadata, String privKey) {
        try {
            String assetId = shipmentService.initiateShipment(AuthService.getCurrentUser(), receiverPk, metadata, privKey);
            Alert success = new Alert(Alert.AlertType.INFORMATION);
            success.setTitle("Shipment Initiated");
            success.setHeaderText("Ledger Entry Created Successfully");
            success.setContentText("Asset ID: " + assetId + "\n\nThe shipment has been bound to the ledger and is awaiting pickup.");
            success.showAndWait();
            onBack();
        } catch (Exception e) {
            showAlert("Execution Failed", "Failed to initiate shipment: " + e.getMessage());
        }
    }

    @FXML
    public void onFindReceiver() {
        nav("directory.fxml");
    }

    @FXML
    public void onPastePk() {
        javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
        if (clipboard.hasString()) {
            receiverPkField.setText(clipboard.getString().trim());
        }
    }

    @FXML
    public void onRecent1() { receiverPkField.setText("04a3f1c92b8e5d7064b2e1a48f03d6c97a5b0e9213fc7d61eb8863f68341295b9c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2"); }
    @FXML
    public void onRecent2() { receiverPkField.setText("04b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4"); }
    @FXML
    public void onRecent3() { receiverPkField.setText("04c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5"); }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.split(" ");
        if (parts.length >= 2) return (parts[0].substring(0,1) + parts[1].substring(0,1)).toUpperCase();        
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
    }

    private String truncatePk(String pk) {
        if (pk == null || pk.length() < 16) return pk;
        return pk.substring(0, 8) + "..." + pk.substring(pk.length() - 8);
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private void nav(String fxml) {
        try { App.loadScene(fxml); } catch (Exception e) { e.printStackTrace(); }
    }

    @FXML public void onBack() { nav("sender_dashboard.fxml"); }
    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onMyShipments() { onBack(); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() { nav("login.fxml"); }
    @FXML public void onAddressBook() { nav("directory.fxml"); }
}
