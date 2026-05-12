package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.ShipmentService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class ShipmentController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label walletPkLabel;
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

    private final ShipmentService shipmentService = new ShipmentService(new ApiClient());

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user != null) {
            userNameLabel.setText(user.getFriendlyName());
            userInitialsLabel.setText(getInitials(user.getFriendlyName()));
            if (walletPkLabel != null) walletPkLabel.setText(user.getPublicKey());
            statusWalletLabel.setText(truncatePk(user.getPublicKey()));
            statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());

            previewSenderPkLabel.setText(truncatePk(user.getPublicKey()));
        }

        fragilityCombo.getItems().addAll("Standard", "Fragile", "Very Fragile", "Industrial");
        fragilityCombo.setValue("Standard");

        // Live updates for preview
        receiverPkField.textProperty().addListener((obs, old, val) -> {
            previewReceiverPkLabel.setText(val.isEmpty() ? "- required -" : truncatePk(val));
        });

        // Date/Time updater
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        Platform.runLater(() -> {
            dateTimeLabel.setText(LocalDateTime.now().format(dtf));
        });
    }

    private String getInitials(String name) {
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.split(" ");
        if (parts.length >= 2) return (parts[0].substring(0,1) + parts[1].substring(0,1)).toUpperCase();        
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
    }

    private String truncatePk(String pk) {
        if (pk == null || pk.length() < 16) return pk;
        return pk.substring(0, 8) + "..." + pk.substring(pk.length() - 8);
    }

    @FXML
    public void onSignAndInitiate() {
        String receiverPk = receiverPkField.getText();
        if (receiverPk == null || receiverPk.isBlank()) {
            showAlert("Validation Error", "Receiver Public Key is required.");
            return;
        }

        String description = descriptionField.getText();
        String reference = referenceField.getText();
        String weight = weightField.getText();
        String dimensions = dimensionsField.getText();
        String fragility = fragilityCombo.getValue();
        String value = valueField.getText();
        String notes = notesArea.getText();

        // Construct metadata JSON
        String metadataJson = String.format(
            "{\"description\":\"%s\", \"reference\":\"%s\", \"weight\":\"%s\", \"dimensions\":\"%s\", \"fragility\":\"%s\", \"value\":\"%s\", \"notes\":\"%s\"}",
            escapeJson(description), escapeJson(reference), escapeJson(weight), escapeJson(dimensions),
            escapeJson(fragility), escapeJson(value), escapeJson(notes)
        );

        // Check if we have the private key in the session (e.g. just registered)
        String pkHex = AuthService.getCurrentPrivateKey();

        if (pkHex != null && !pkHex.isBlank()) {
            initiate(pkHex, receiverPk, metadataJson);
        } else {
            // Prompt for the Private Key to sign the transaction.
            TextInputDialog dialog = new TextInputDialog();
            dialog.setTitle("Sign Transaction");
            dialog.setHeaderText("Enter your Private Key (Hex) to sign the GENESIS transaction.");
            dialog.setContentText("Private Key:");

            dialog.showAndWait().ifPresent(inputPk -> {
                initiate(inputPk, receiverPk, metadataJson);
            });
        }
    }

    private void initiate(String pkHex, String receiverPk, String metadataJson) {
        try {
            String assetId = shipmentService.initiateShipment(AuthService.getCurrentUser(), receiverPk, metadataJson, pkHex);
            showAlert("Success", "Shipment initiated successfully!\nAsset ID: " + assetId);
            onBack();
        } catch (Exception e) {
            showAlert("Error", "Failed to initiate shipment: " + e.getMessage());
        }
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\"", "\\\"");
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private void nav(String fxml) {
        try {
            if (App.class.getResource("/fxml/" + fxml) != null) {
                App.loadScene(fxml);
            } else {
                showAlert("Coming Soon", "The " + fxml + " screen is currently under development.");
            }
        } catch (Exception e) {
            System.err.println("Navigation failed for " + fxml + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Mock handlers
    @FXML public void onFindReceiver() { showAlert("Placeholder", "Find Receiver dialog coming soon."); }       
    @FXML public void onPastePk() { showAlert("Placeholder", "Paste Public Key from clipboard."); }
    @FXML public void onAddressBook() { showAlert("Placeholder", "Address Book coming soon."); }

    @FXML public void onRecent1() { receiverPkField.setText("04b123...890"); }
    @FXML public void onRecent2() { receiverPkField.setText("04c456...123"); }
    @FXML public void onRecent3() { receiverPkField.setText("04d789...456"); }

    @FXML
    public void onBack() {
        User user = AuthService.getCurrentUser();
        if (user != null && user.getRole() == User.Role.ADMIN) {
            nav("admin_dashboard.fxml");
        } else {
            nav("sender_dashboard.fxml");
        }
    }

    @FXML
    public void onDashboard() {
        onBack();
    }

    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onNewShipment() { /* Already here */ }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() { nav("login.fxml"); }
}














