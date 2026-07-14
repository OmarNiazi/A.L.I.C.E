package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import com.alice.service.DeliveryService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * JavaFX controller for UC-05. The asset is read from the live API before the
 * receiver is allowed to sign, so the UI can explain both state and receiver
 * authorization failures before the write is attempted.
 */
public class ConfirmDeliveryController {

    @FXML private Label userInitialsLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userRoleLabel;

    @FXML private HBox initiateShipmentItem;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox reportDamageItem;
    @FXML private HBox integrityCheckItem;
    @FXML private VBox adminSection;

    @FXML private TextField assetIdField;
    @FXML private Button lookupButton;
    @FXML private ProgressIndicator lookupProgress;
    @FXML private Label errorLabel;
    @FXML private Label emptyStateLabel;
    @FXML private VBox assetContextBox;

    @FXML private Label assetIdValueLabel;
    @FXML private Label assetStatusLabel;
    @FXML private Label damageStateLabel;
    @FXML private Label senderLabel;
    @FXML private Label holderLabel;
    @FXML private Label receiverLabel;
    @FXML private TextArea metadataArea;
    @FXML private Label authorizationBadge;
    @FXML private Label authorizationMessageLabel;

    @FXML private CheckBox deliveryConditionCheck;
    @FXML private Button reportDamageFirstButton;
    @FXML private Label previewAssetIdLabel;
    @FXML private Label previewReceiverPkLabel;
    @FXML private Label previewStatusLabel;
    @FXML private Label previewTimestampLabel;
    @FXML private Label previewSignatureLabel;
    @FXML private Button confirmButton;

    @FXML private VBox successBox;
    @FXML private Label successTxLabel;
    @FXML private Label statusMessageLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final AssetQueryService assetQueryService = new AssetQueryService(apiClient);
    private final DeliveryService deliveryService = new DeliveryService(apiClient);

    private ApiClient.AssetStatusResult loadedAsset;
    private boolean deliveryAllowed;
    private Task<?> activeTask;

    @FXML
    public void initialize() {
        hide(errorLabel);
        hide(successBox);
        hide(assetContextBox);
        show(emptyStateLabel);
        lookupProgress.setVisible(false);
        lookupProgress.setManaged(false);
        confirmButton.setDisable(true);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            statusMessageLabel.setText("Session expired");
            Platform.runLater(() -> nav("login.fxml"));
            return;
        }

        if (App.getStage() != null) {
            App.getStage().setTitle("A.L.I.C.E. - Confirm Delivery");
        }

        userNameLabel.setText(user.getFriendlyName());
        userInitialsLabel.setText(initials(user));
        userRoleLabel.setText(user.getRole().name());
        statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
        previewReceiverPkLabel.setText(truncatePk(user.getPublicKey()));
        applyRoleVisibility(user.getRole());
        updateDateTime();

        assetIdField.textProperty().addListener((obs, oldValue, newValue) -> {
            if (loadedAsset != null && !loadedAsset.assetId().equals(newValue.trim())) {
                clearLoadedAsset();
            }
        });

        Platform.runLater(assetIdField::requestFocus);

        if (user.getRole() != User.Role.RECEIVER && user.getRole() != User.Role.ADMIN) {
            showError("Only the intended receiver can confirm final delivery. You may still look up an asset to inspect its state.");
        }
    }

    /** Receives a dashboard-selected asset after this screen has loaded. */
    public void setInitialAssetId(String assetId) {
        String normalized = assetId == null ? "" : assetId.trim();
        if (normalized.isEmpty()) return;
        assetIdField.setText(normalized);
        Platform.runLater(this::onLookup);
    }

    @FXML
    public void onLookup() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }

        String assetId = assetIdField.getText() == null ? "" : assetIdField.getText().trim();
        if (assetId.isEmpty()) {
            showError("Enter an asset ID before looking it up.");
            assetIdField.requestFocus();
            return;
        }

        clearError();
        hide(successBox);
        setLookupRunning(true, "Looking up asset " + shortAsset(assetId) + "...");

        Task<ApiClient.AssetStatusResult> task = new Task<>() {
            @Override
            protected ApiClient.AssetStatusResult call() throws Exception {
                return assetQueryService.getAssetStatus(assetId, user.getPublicKey());
            }
        };
        activeTask = task;

        task.setOnSucceeded(event -> {
            if (activeTask != task) return;
            setLookupRunning(false, "Lookup complete");
            ApiClient.AssetStatusResult status = task.getValue();
            if (status == null) {
                clearLoadedAsset();
                showError("Asset not found: " + assetId);
                statusMessageLabel.setText("Asset not found");
                return;
            }
            assetIdField.setText(status.assetId());
            applyAsset(status, user);
        });

        task.setOnFailed(event -> {
            if (activeTask != task) return;
            setLookupRunning(false, "Lookup failed");
            clearLoadedAsset();
            Throwable error = task.getException();
            showError("Could not load asset: " + messageOf(error));
        });

        Thread thread = new Thread(task, "alice-confirm-delivery-lookup");
        thread.setDaemon(true);
        thread.start();
    }

    private void applyAsset(ApiClient.AssetStatusResult status, User user) {
        loadedAsset = status;
        show(assetContextBox);
        hide(emptyStateLabel);

        assetIdValueLabel.setText(status.assetId());
        assetStatusLabel.setText(status.currentStatus());
        setBadge(assetStatusLabel, statusBadgeClass(status.currentStatus()));
        damageStateLabel.setText(status.damaged() ? "DAMAGED" : "NO DAMAGE FLAG");
        setBadge(damageStateLabel, status.damaged() ? "badge-bad" : "badge-ok");
        senderLabel.setText(nameWithKey(status.senderName(), status.senderPK()));
        holderLabel.setText(nameWithKey(status.holderName(), status.currentHolderPK()));
        receiverLabel.setText(nameWithKey(status.receiverName(), status.receiverPK()));
        metadataArea.setText(status.metadataJson() == null || status.metadataJson().isBlank()
            ? "(no metadata)" : status.metadataJson());

        boolean roleAllowed = user.getRole() == User.Role.RECEIVER || user.getRole() == User.Role.ADMIN;
        boolean intendedReceiver = user.getPublicKey() != null
            && user.getPublicKey().equals(status.receiverPK());
        boolean stateAllowed = "IN_TRANSIT".equals(status.currentStatus())
            || "DAMAGED".equals(status.currentStatus());
        deliveryAllowed = roleAllowed && intendedReceiver && stateAllowed;

        if (!roleAllowed) {
            setAuthorization(false, "Your role cannot confirm final delivery.");
        } else if (!intendedReceiver) {
            setAuthorization(false, "The signed-in wallet is not this shipment's intended receiver.");
        } else if (!stateAllowed) {
            setAuthorization(false, "Delivery cannot be confirmed from status " + status.currentStatus() + ".");
        } else {
            setAuthorization(true, "Wallet matches the intended receiver. This asset is ready for final delivery confirmation.");
        }

        boolean alreadyDamaged = damageWasReported(status);
        deliveryConditionCheck.setSelected(alreadyDamaged);
        deliveryConditionCheck.setDisable(true);
        deliveryConditionCheck.setText(alreadyDamaged
            ? "Damage report present - final status will be DELIVERED_DAMAGED"
            : "No damage report is recorded - final status will be DELIVERED");
        setVisible(reportDamageFirstButton, deliveryAllowed && !alreadyDamaged);

        previewAssetIdLabel.setText(status.assetId());
        updateDeliveryPreview();
        confirmButton.setDisable(!deliveryAllowed);
        statusMessageLabel.setText(deliveryAllowed ? "Ready to sign" : "Confirmation unavailable");
        updateDateTime();
    }

    @FXML
    public void onConfirmDelivery() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }
        if (loadedAsset == null || !deliveryAllowed) {
            showError("Look up an eligible shipment assigned to your wallet before confirming delivery.");
            return;
        }

        String deliveryStatus = deliveryStatusFor(loadedAsset);
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Confirm Final Delivery");
        confirmation.setHeaderText("Sign DELIVERY transaction for " + shortAsset(loadedAsset.assetId()) + "?");
        confirmation.setContentText("Final status: " + deliveryStatus
            + "\n\nThis signed ledger entry is permanent and cannot be undone.");
        Optional<ButtonType> response = confirmation.showAndWait();
        if (response.isEmpty() || response.get() != ButtonType.OK) return;

        String privateKey = AuthService.getCurrentPrivateKey();
        if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
            SigningKeyInput input = promptForPrivateKey();
            if (input == null) return;
            privateKey = input.privateKeyHex().trim();
            if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
                showError("The private key does not match the signed-in receiver wallet.");
                return;
            }
            if (input.cacheForSession()) {
                AuthService.setSessionPrivateKey(privateKey);
            }
        }

        performConfirmation(loadedAsset.assetId(), user, deliveryStatus, privateKey);
    }

    private void performConfirmation(String assetId, User user, String deliveryStatus, String privateKey) {
        clearError();
        hide(successBox);
        setSubmitRunning(true, "Signing and submitting DELIVERY transaction...");

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return deliveryService.confirmDelivery(
                    assetId, user.getPublicKey(), deliveryStatus, privateKey);
            }
        };
        activeTask = task;

        task.setOnSucceeded(event -> {
            if (activeTask != task) return;
            setSubmitRunning(false, "Delivery confirmed");
            deliveryAllowed = false;
            confirmButton.setDisable(true);
            deliveryConditionCheck.setDisable(true);
            setVisible(reportDamageFirstButton, false);
            assetStatusLabel.setText(deliveryStatus);
            setBadge(assetStatusLabel, "badge-ok");
            successTxLabel.setText("Transaction hash: " + task.getValue());
            show(successBox);
            authorizationBadge.setText("COMPLETED");
            setBadge(authorizationBadge, "badge-ok");
            authorizationMessageLabel.setText("Final delivery was recorded on the ledger.");
            updateDateTime();
        });

        task.setOnFailed(event -> {
            if (activeTask != task) return;
            setSubmitRunning(false, "Confirmation failed");
            Throwable error = task.getException();
            showError("Could not confirm delivery: " + messageOf(error));
            confirmButton.setDisable(!deliveryAllowed);
        });

        Thread thread = new Thread(task, "alice-confirm-delivery-submit");
        thread.setDaemon(true);
        thread.start();
    }

    private SigningKeyInput promptForPrivateKey() {
        Dialog<SigningKeyInput> dialog = new Dialog<>();
        dialog.setTitle("Private Key Required");
        dialog.setHeaderText("Sign the DELIVERY transaction with your receiver wallet");
        ButtonType continueButton = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(continueButton, ButtonType.CANCEL);

        PasswordField keyField = new PasswordField();
        keyField.setPromptText("Private key hex");
        keyField.setPrefWidth(500);
        CheckBox cacheForSession = new CheckBox("Remember this key for the current session");
        cacheForSession.setSelected(true);
        Label note = new Label("The private key is used locally for signing and is never sent to the API.");
        note.setWrapText(true);

        VBox content = new VBox(10, note, keyField, cacheForSession);
        content.setPrefWidth(520);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> {
            if (button != continueButton) return null;
            String key = keyField.getText() == null ? "" : keyField.getText().trim();
            return key.isEmpty() ? null : new SigningKeyInput(key, cacheForSession.isSelected());
        });
        return dialog.showAndWait().orElse(null);
    }

    private void setLookupRunning(boolean running, String message) {
        lookupButton.setDisable(running);
        confirmButton.setDisable(running || !deliveryAllowed);
        lookupProgress.setManaged(running);
        lookupProgress.setVisible(running);
        statusMessageLabel.setText(message);
    }

    private void setSubmitRunning(boolean running, String message) {
        assetIdField.setDisable(running);
        lookupButton.setDisable(running);
        deliveryConditionCheck.setDisable(true);
        reportDamageFirstButton.setDisable(running);
        confirmButton.setDisable(running || !deliveryAllowed);
        lookupProgress.setManaged(running);
        lookupProgress.setVisible(running);
        statusMessageLabel.setText(message);
    }

    private void setAuthorization(boolean allowed, String message) {
        authorizationBadge.setText(allowed ? "AUTHORIZED" : "NOT AUTHORIZED");
        setBadge(authorizationBadge, allowed ? "badge-ok" : "badge-bad");
        authorizationMessageLabel.setText(message);
    }

    private void updateDeliveryPreview() {
        previewStatusLabel.setText(loadedAsset == null ? "-" : deliveryStatusFor(loadedAsset));
        previewTimestampLabel.setText("generated at sign time");
        previewSignatureLabel.setText("ECDSA secp256r1 (local)");
    }

    private void clearLoadedAsset() {
        loadedAsset = null;
        deliveryAllowed = false;
        confirmButton.setDisable(true);
        deliveryConditionCheck.setDisable(true);
        deliveryConditionCheck.setSelected(false);
        deliveryConditionCheck.setText("Lookup an asset to derive its delivery condition");
        setVisible(reportDamageFirstButton, false);
        previewAssetIdLabel.setText("- look up an asset -");
        hide(assetContextBox);
        show(emptyStateLabel);
    }

    private void applyRoleVisibility(User.Role role) {
        setVisible(initiateShipmentItem, role == User.Role.SENDER || role == User.Role.ADMIN);
        setVisible(acceptCustodyItem, role == User.Role.COURIER || role == User.Role.ADMIN);
        setVisible(reportDamageItem,
            role == User.Role.COURIER || role == User.Role.RECEIVER || role == User.Role.ADMIN);
        setVisible(integrityCheckItem, role == User.Role.ADMIN);
        setVisible(adminSection, role == User.Role.ADMIN);
    }

    private void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    @FXML public void onRefresh() {
        updateDateTime();
        if (loadedAsset != null) onLookup();
    }

    @FXML public void onBack() { onDashboard(); }

    @FXML public void onDashboard() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }
        switch (user.getRole()) {
            case ADMIN -> nav("admin_dashboard.fxml");
            case SENDER -> nav("sender_dashboard.fxml");
            case COURIER -> nav("courier_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
        }
    }

    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onInitiateShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onReportDamage() {
        try {
            ReportDamageController controller = App.loadScene("report_damage.fxml");
            controller.setInitialAssetId(loadedAsset == null ? null : loadedAsset.assetId());
        } catch (Exception error) {
            showError("Could not load report_damage.fxml: " + messageOf(error));
        }
    }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onIntegrityCheck() { nav("integrity_check.fxml"); }
    @FXML public void onManageUsers() { nav("directory.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }

    @FXML public void onSidebarLogout() {
        if (activeTask != null) activeTask.cancel(true);
        AuthService.logout();
        nav("login.fxml");
    }

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception error) {
            showError("Could not load " + fxml + ": " + messageOf(error));
        }
    }

    private void updateDateTime() {
        dateTimeLabel.setText(LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")));
    }

    private void showError(String message) {
        errorLabel.setText(message);
        show(errorLabel);
    }

    private void clearError() {
        errorLabel.setText("");
        hide(errorLabel);
    }

    private void show(Node node) {
        node.setManaged(true);
        node.setVisible(true);
    }

    private void hide(Node node) {
        node.setManaged(false);
        node.setVisible(false);
    }

    private void setBadge(Label label, String badgeClass) {
        label.getStyleClass().removeAll(
            "badge-ok", "badge-bad", "badge-warn", "badge-info", "badge-neutral");
        if (!label.getStyleClass().contains("badge")) label.getStyleClass().add("badge");
        label.getStyleClass().add(badgeClass);
    }

    private String statusBadgeClass(String status) {
        if (status == null) return "badge-neutral";
        return switch (status) {
            case "IN_TRANSIT" -> "badge-info";
            case "DAMAGED" -> "badge-bad";
            case "DELIVERED", "DELIVERED_DAMAGED" -> "badge-ok";
            default -> "badge-neutral";
        };
    }

    private String nameWithKey(String name, String key) {
        String displayName = name == null || name.isBlank() ? "Unknown" : name;
        return displayName + " (" + truncatePk(key) + ")";
    }

    private String truncatePk(String key) {
        if (key == null || key.isBlank()) return "-";
        if (key.length() < 18) return key;
        return key.substring(0, 8) + "..." + key.substring(key.length() - 8);
    }

    private String initials(User user) {
        String source = user.getFriendlyName() == null || user.getFriendlyName().isBlank()
            ? user.getUsername() : user.getFriendlyName();
        String[] parts = source.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
            .toUpperCase(Locale.ROOT);
    }

    private String shortAsset(String assetId) {
        if (assetId == null || assetId.length() < 12) return assetId == null ? "" : assetId;
        return "PKG-" + assetId.substring(0, 4).toUpperCase(Locale.ROOT)
            + "-" + assetId.substring(assetId.length() - 4).toUpperCase(Locale.ROOT);
    }

    private boolean damageWasReported(ApiClient.AssetStatusResult status) {
        return status != null && (status.damaged() || "DAMAGED".equals(status.currentStatus()));
    }

    private String deliveryStatusFor(ApiClient.AssetStatusResult status) {
        return damageWasReported(status) ? "DELIVERED_DAMAGED" : "DELIVERED";
    }

    @SuppressWarnings("unused")
    private String formatDateTime(long millis) {
        if (millis <= 0) return "-";
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"));
    }

    private String messageOf(Throwable error) {
        if (error == null) return "unknown error";
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    private record SigningKeyInput(String privateKeyHex, boolean cacheForSession) {}
}
