package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.DamageService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

public class ReportDamageController {

    @FXML private Label userInitialsLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userRoleLabel;

    @FXML private HBox initiateShipmentItem;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox myShipmentsItem;
    @FXML private HBox reportDamageItem;
    @FXML private HBox integrityCheckItem;
    @FXML private VBox adminSection;

    @FXML private Label errorLabel;

    @FXML private TextField assetIdField;
    @FXML private TextArea descriptionArea;
    @FXML private Button submitButton;

    @FXML private Label previewAssetIdLabel;
    @FXML private Label previewReporterPkLabel;
    @FXML private Label previewTimestampLabel;
    @FXML private Label previewSignatureLabel;

    @FXML private VBox successBox;
    @FXML private Label successTxLabel;

    @FXML private Label statusMessageLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final DamageService damageService = new DamageService(apiClient);

    public void setInitialAssetId(String assetId) {
        assetIdField.setText(assetId == null ? "" : assetId.trim());
        Platform.runLater(descriptionArea::requestFocus);
    }

    @FXML
    public void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
        successBox.setManaged(false);
        successBox.setVisible(false);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }

        userNameLabel.setText(user.getFriendlyName());
        userInitialsLabel.setText(initials(user));
        userRoleLabel.setText(user.getRole().name());
        statusUserLabel.setText(user.getFriendlyName() + " · " + user.getRole());

        previewReporterPkLabel.setText(truncateKey(user.getPublicKey()));

        applyRoleVisibility(user.getRole());

        assetIdField.textProperty().addListener((obs, old, val) -> {
            if (val == null || val.isBlank()) {
                previewAssetIdLabel.setText("- required -");
                previewAssetIdLabel.setStyle("-fx-text-fill: -alice-bad;");
            } else {
                previewAssetIdLabel.setText(val.trim());
                previewAssetIdLabel.setStyle("-fx-text-fill: -alice-ink;");
            }
        });

        Platform.runLater(() ->
            dateTimeLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"))));
    }

    private void applyRoleVisibility(User.Role role) {
        setVisible(initiateShipmentItem, role == User.Role.SENDER || role == User.Role.ADMIN);
        setVisible(acceptCustodyItem, role == User.Role.COURIER || role == User.Role.ADMIN);
        setVisible(myShipmentsItem, role == User.Role.SENDER || role == User.Role.ADMIN);
        setVisible(reportDamageItem, role == User.Role.COURIER || role == User.Role.RECEIVER || role == User.Role.ADMIN);
        setVisible(integrityCheckItem, role == User.Role.ADMIN);
        setVisible(adminSection, role == User.Role.ADMIN);
    }

    private void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    @FXML
    public void onSubmit() {
        clearError();
        hideSuccess();

        String assetId = assetIdField.getText() == null ? "" : assetIdField.getText().trim();
        String description = descriptionArea.getText() == null ? "" : descriptionArea.getText().trim();

        if (assetId.isEmpty()) {
            showError("Please enter the Asset ID of the damaged shipment.");
            return;
        }
        if (description.isEmpty()) {
            showError("Please describe the damage before submitting.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Report Damage");
        confirm.setHeaderText("Sign DAMAGE_FLAG transaction?");
        confirm.setContentText("This creates a permanent, signed entry on the ledger for asset " + assetId
            + ". It cannot be edited or removed once submitted.");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) {
            return;
        }

        String privateKey = AuthService.getCurrentPrivateKey();
        if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
            privateKey = promptForPrivateKey("Report Damage");
            if (privateKey == null || privateKey.isBlank()) {
                return;
            }
        }
        if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
            showError("The private key does not match the signed-in user's public key.");
            return;
        }
        AuthService.setSessionPrivateKey(privateKey.trim());

        performReport(assetId, description, privateKey);
    }

    private void performReport(String assetId, String description, String privateKey) {
        User user = AuthService.getCurrentUser();
        if (user == null) { nav("login.fxml"); return; }

        statusMessageLabel.setText("Signing DAMAGE_FLAG transaction...");
        submitButton.setDisable(true);

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return damageService.reportDamage(assetId, user.getPublicKey(), description, privateKey);
            }
        };

        task.setOnSucceeded(e -> {
            submitButton.setDisable(false);
            String txHash = task.getValue();
            successTxLabel.setText("Transaction hash: " + txHash);
            successBox.setManaged(true);
            successBox.setVisible(true);
            statusMessageLabel.setText("Damage report submitted");
            assetIdField.clear();
            descriptionArea.clear();
            previewAssetIdLabel.setText("- required -");
            previewAssetIdLabel.setStyle("-fx-text-fill: -alice-bad;");
        });

        task.setOnFailed(e -> {
            submitButton.setDisable(false);
            Throwable ex = task.getException();
            showError("Failed to report damage: " + (ex != null ? ex.getMessage() : "unknown error"));
            statusMessageLabel.setText("Submit failed");
        });

        Thread t = new Thread(task, "alice-report-damage");
        t.setDaemon(true);
        t.start();
    }

    private String promptForPrivateKey(String operationTitle) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Private Key Required");
        dialog.setHeaderText("Private key needed for " + operationTitle);
        ButtonType submit = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

        TextArea keyField = new TextArea();
        keyField.setPromptText("Paste your private key hex here...");
        keyField.setPrefRowCount(3);
        keyField.setWrapText(true);

        VBox content = new VBox(10,
            new Label("Your private key is needed to sign this transaction."),
            keyField,
            new Label("A valid key is kept only for this signed-in session.")
        );
        content.setPrefWidth(500);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> {
            if (button == submit) {
                String key = keyField.getText().trim();
                return key.isEmpty() ? null : key;
            }
            return null;
        });

        return dialog.showAndWait().orElse(null);
    }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private String truncateKey(String key) {
        if (key == null || key.length() < 16) return key == null ? "" : key;
        return key.substring(0, 8) + "..." + key.substring(key.length() - 8);
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setManaged(true);
        errorLabel.setVisible(true);
    }

    private void clearError() {
        errorLabel.setText("");
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
    }

    private void hideSuccess() {
        successBox.setManaged(false);
        successBox.setVisible(false);
    }

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            showError("Could not load screen " + fxml + ": " + e.getMessage());
        }
    }

    @FXML
    public void onBack() {
        User user = AuthService.getCurrentUser();
        if (user == null) { nav("login.fxml"); return; }
        switch (user.getRole()) {
            case ADMIN -> nav("admin_dashboard.fxml");
            case COURIER -> nav("courier_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
            default -> nav("sender_dashboard.fxml");
        }
    }

    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onNewShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onIntegrityCheck() { nav("integrity_check.fxml"); }
    @FXML public void onManageUsers() { nav("directory.fxml"); }
    @FXML public void onAddressBook() { nav("directory.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() {
        AuthService.logout();
        nav("login.fxml");
    }
}
