package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.CustodyService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class CustodyController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label statusWalletLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    @FXML private TextField assetIdField;
    @FXML private Label currentHolderLabel;
    @FXML private Label currentStatusLabel;
    @FXML private VBox assetDetailsBox;

    @FXML private Label previewAssetIdLabel;
    @FXML private Label previewFromPkLabel;
    @FXML private Label previewToPkLabel;
    @FXML private Label previewTimestampLabel;
    @FXML private Label previewSignatureLabel;

    private final CustodyService custodyService = new CustodyService(new ApiClient());
    private final ApiClient apiClient = new ApiClient();
    private String currentFromPk = null;

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user != null) {
            userNameLabel.setText(user.getFriendlyName());
            userInitialsLabel.setText(getInitials(user.getFriendlyName()));
            statusWalletLabel.setText(truncatePk(user.getPublicKey()));
            statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());

            previewToPkLabel.setText(truncatePk(user.getPublicKey()));
        }

        assetDetailsBox.setVisible(false);
        assetDetailsBox.setManaged(false);

        // Date/Time updater
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        Platform.runLater(() -> {
            dateTimeLabel.setText(LocalDateTime.now().format(dtf));
        });
    }

    @FXML
    public void onLookupAsset() {
        String assetId = assetIdField.getText().trim();
        if (assetId.isEmpty()) {
            showAlert("Input Required", "Please enter an Asset ID.");
            return;
        }

        try {
            ApiClient.AssetStatusResult result = apiClient.getAssetStatus(assetId, AuthService.getCurrentUser().getPublicKey());
            if (result != null) {
                currentHolderLabel.setText(result.holderName() + " (" + truncatePk(result.currentHolderPK()) + ")");
                currentStatusLabel.setText(result.currentStatus());
                currentFromPk = result.currentHolderPK();
                
                previewAssetIdLabel.setText(assetId);
                previewFromPkLabel.setText(truncatePk(currentFromPk));
                
                assetDetailsBox.setVisible(true);
                assetDetailsBox.setManaged(true);
            } else {
                showAlert("Not Found", "Asset with ID " + assetId + " not found.");
                assetDetailsBox.setVisible(false);
                assetDetailsBox.setManaged(false);
            }
        } catch (Exception e) {
            showAlert("Error", "Failed to lookup asset: " + e.getMessage());
        }
    }

    @FXML
    public void onAcceptCustody() {
        if (currentFromPk == null) {
            showAlert("Error", "Please lookup an asset first.");
            return;
        }

        String assetId = assetIdField.getText().trim();
        User user = AuthService.getCurrentUser();
        String pkHex = AuthService.getCurrentPrivateKey();

        if (pkHex != null && !pkHex.isBlank()) {
            performAccept(assetId, currentFromPk, user.getPublicKey(), pkHex);
        } else {
            TextInputDialog dialog = new TextInputDialog();
            dialog.setTitle("Sign Transaction");
            dialog.setHeaderText("Enter your Private Key (Hex) to sign the CUSTODY_TRANSFER transaction.");
            dialog.setContentText("Private Key:");

            dialog.showAndWait().ifPresent(inputPk -> {
                performAccept(assetId, currentFromPk, user.getPublicKey(), inputPk);
            });
        }
    }

    private void performAccept(String assetId, String fromPk, String courierPk, String privateKeyHex) {
        try {
            String txHash = custodyService.acceptCustody(assetId, fromPk, courierPk, privateKeyHex);
            showAlert("Success", "Custody accepted successfully!\nTransaction Hash: " + txHash);
            onBack();
        } catch (Exception e) {
            showAlert("Error", "Failed to accept custody: " + e.getMessage());
        }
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

    @FXML public void onBack() {
        User user = AuthService.getCurrentUser();
        if (user != null && user.getRole() == User.Role.ADMIN) {
            nav("admin_dashboard.fxml");
        } else {
            nav("courier_dashboard.fxml");
        }
    }

    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onInitiateShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() { nav("login.fxml"); }
}
