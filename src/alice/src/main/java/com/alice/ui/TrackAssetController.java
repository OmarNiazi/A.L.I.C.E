package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class TrackAssetController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label userRoleLabel;

    @FXML private HBox initiateShipmentItem;
    @FXML private HBox myShipmentsItem;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox reportDamageItem;
    @FXML private HBox integrityCheckItem;

    @FXML private TextField assetIdField;
    @FXML private Button trackBtn;

    @FXML private Label errorLabel;
    @FXML private Label emptyStateLabel;
    @FXML private VBox resultBox;

    @FXML private Label assetIdValueLabel;
    @FXML private Label statusBadgeLabel;
    @FXML private Label damagedBadgeLabel;
    @FXML private Label holderNameLabel;
    @FXML private Label senderNameLabel;
    @FXML private Label receiverNameLabel;
    @FXML private Label genesisTimestampLabel;
    @FXML private Label lastUpdatedLabel;
    @FXML private TextArea metadataArea;

    @FXML private Label pathSenderLabel;
    @FXML private Label pathHolderLabel;
    @FXML private Label pathReceiverLabel;

    @FXML private Label statusMessageLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final AssetQueryService assetQueryService = new AssetQueryService(apiClient);

    private String lastAssetId;

    @FXML
    public void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
        resultBox.setManaged(false);
        resultBox.setVisible(false);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            Platform.runLater(() -> nav("login.fxml"));
            return;
        }
        userNameLabel.setText(user.getFriendlyName());
        userInitialsLabel.setText(initials(user));
        userRoleLabel.setText(user.getRole().name());
        statusUserLabel.setText(user.getFriendlyName() + " · " + user.getRole());
        applyRoleVisibility(user.getRole());

        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        Platform.runLater(() -> {
            dateTimeLabel.setText(LocalDateTime.now().format(dtf));
            assetIdField.requestFocus();
        });
    }

    private void applyRoleVisibility(User.Role role) {
        boolean canInitiate = role == User.Role.SENDER || role == User.Role.ADMIN;
        boolean canAcceptCustody = role == User.Role.COURIER || role == User.Role.ADMIN;
        boolean canReportDamage = role == User.Role.COURIER
            || role == User.Role.RECEIVER || role == User.Role.ADMIN;
        boolean isAdmin = role == User.Role.ADMIN;

        setItemVisible(initiateShipmentItem, canInitiate);
        setItemVisible(myShipmentsItem, role == User.Role.SENDER || role == User.Role.ADMIN);
        setItemVisible(acceptCustodyItem, canAcceptCustody);
        setItemVisible(reportDamageItem, canReportDamage);
        setItemVisible(integrityCheckItem, isAdmin);
    }

    private void setItemVisible(HBox item, boolean visible) {
        item.setVisible(visible);
        item.setManaged(visible);
    }

    @FXML
    public void onTrack() {
        String assetId = assetIdField.getText().trim();
        if (assetId.isEmpty()) {
            showError("Please enter an asset ID.");
            return;
        }
        performTrack(assetId);
    }

    /** Opens this screen on a specific asset and immediately performs the lookup. */
    public void loadAsset(String assetId) {
        if (assetId == null || assetId.isBlank()) return;
        String normalized = assetId.trim();
        assetIdField.setText(normalized);
        performTrack(normalized);
    }

    @FXML
    public void onRefresh() {
        if (lastAssetId != null) {
            performTrack(lastAssetId);
        }
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        dateTimeLabel.setText(LocalDateTime.now().format(dtf));
    }

    private void performTrack(String assetId) {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        clearError();
        trackBtn.setDisable(true);
        statusMessageLabel.setText("Looking up…");

        Task<ApiClient.AssetStatusResult> task = new Task<>() {
            @Override
            protected ApiClient.AssetStatusResult call() throws Exception {
                return assetQueryService.getAssetStatus(assetId, user.getPublicKey());
            }
        };

        task.setOnSucceeded(e -> {
            trackBtn.setDisable(false);
            lastAssetId = assetId;
            ApiClient.AssetStatusResult status = task.getValue();
            if (status == null) {
                hideResult();
                showError("Asset not found: " + assetId);
                statusMessageLabel.setText("Asset not found · " + assetId);
            } else {
                applyStatus(status);
                statusMessageLabel.setText("Asset found · " + assetId);
            }
        });

        task.setOnFailed(e -> {
            trackBtn.setDisable(false);
            hideResult();
            Throwable ex = task.getException();
            String message = ex != null ? ex.getMessage() : "Unknown error";
            showError("Failed to look up asset: " + message);
            statusMessageLabel.setText("Error");
        });

        Thread thread = new Thread(task, "alice-track-asset");
        thread.setDaemon(true);
        thread.start();
    }

    private void applyStatus(ApiClient.AssetStatusResult status) {
        emptyStateLabel.setManaged(false);
        emptyStateLabel.setVisible(false);
        resultBox.setManaged(true);
        resultBox.setVisible(true);

        assetIdValueLabel.setText(status.assetId());
        statusBadgeLabel.setText(status.currentStatus());
        statusBadgeLabel.getStyleClass().removeAll("badge-ok", "badge-warn", "badge-bad", "badge-info", "badge-neutral");
        statusBadgeLabel.getStyleClass().add(statusBadgeClass(status.currentStatus()));

        damagedBadgeLabel.setManaged(status.damaged());
        damagedBadgeLabel.setVisible(status.damaged());

        holderNameLabel.setText(nameWithKey(status.holderName(), status.currentHolderPK()));
        senderNameLabel.setText(nameWithKey(status.senderName(), status.senderPK()));
        receiverNameLabel.setText(nameWithKey(status.receiverName(), status.receiverPK()));
        genesisTimestampLabel.setText(formatDateTime(status.genesisTimestamp()));
        lastUpdatedLabel.setText(formatDateTime(status.lastUpdated()));
        metadataArea.setText(status.metadataJson() == null || status.metadataJson().isBlank()
            ? "(no metadata)" : status.metadataJson());

        pathSenderLabel.setText(shortName(status.senderName()));
        pathHolderLabel.setText(shortName(status.holderName()));
        pathReceiverLabel.setText(shortName(status.receiverName()));
    }

    private void hideResult() {
        resultBox.setManaged(false);
        resultBox.setVisible(false);
        emptyStateLabel.setManaged(true);
        emptyStateLabel.setVisible(true);
    }

    @FXML
    public void onAuditTrail() {
        try {
            AuditTrailController controller = App.loadScene("audit_trail.fxml");
            if (lastAssetId != null) controller.loadAsset(lastAssetId);
        } catch (Exception e) {
            showNavigationError("audit_trail.fxml", e);
        }
    }

    @FXML
    public void onIntegrityCheck() {
        nav("integrity_check.fxml");
    }

    @FXML
    public void onInitiateShipment() {
        nav("initiate_shipment.fxml");
    }

    @FXML
    public void onMyShipments() {
        nav("my_shipments.fxml");
    }

    @FXML
    public void onAcceptCustody() {
        try {
            CustodyController controller = App.loadScene("accept_custody.fxml");
            controller.setAssetId(lastAssetId);
        } catch (Exception e) {
            showNavigationError("accept_custody.fxml", e);
        }
    }

    @FXML
    public void onReportDamage() {
        try {
            ReportDamageController controller = App.loadScene("report_damage.fxml");
            controller.setInitialAssetId(lastAssetId);
        } catch (Exception e) {
            showNavigationError("report_damage.fxml", e);
        }
    }

    @FXML
    public void onDirectory() {
        nav("directory.fxml");
    }

    @FXML
    public void onAddressBook() {
        nav("directory.fxml");
    }

    @FXML
    public void onProfile() {
        nav("profile.fxml");
    }

    @FXML
    public void onSidebarLogout() {
        AuthService.logout();
        nav("login.fxml");
    }

    @FXML
    public void onDashboard() {
        onBack();
    }

    @FXML
    public void onBack() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }
        switch (user.getRole()) {
            case ADMIN    -> nav("admin_dashboard.fxml");
            case SENDER   -> nav("sender_dashboard.fxml");
            case COURIER  -> nav("courier_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
        }
    }

    private String statusBadgeClass(String status) {
        if (status == null) return "badge-neutral";
        return switch (status) {
            case "IN_TRANSIT" -> "badge-info";
            case "CREATED" -> "badge-neutral";
            case "DELIVERED", "DELIVERED_DAMAGED" -> "badge-ok";
            case "DAMAGED" -> "badge-bad";
            default -> "badge-neutral";
        };
    }

    private String nameWithKey(String name, String publicKey) {
        String label = (name == null || name.isBlank()) ? "-" : name;
        return label + " (" + truncatePk(publicKey) + ")";
    }

    private String shortName(String name) {
        return (name == null || name.isBlank()) ? "-" : name;
    }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.split(" ");
        if (parts.length >= 2) return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase();
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
    }

    private String truncatePk(String pk) {
        if (pk == null || pk.length() < 16) return pk == null ? "-" : pk;
        return pk.substring(0, 8) + "..." + pk.substring(pk.length() - 8);
    }

    private String formatDateTime(long millis) {
        if (millis <= 0) return "-";
        LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return dt.format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss"));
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

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            showNavigationError(fxml, e);
        }
    }

    private void showNavigationError(String fxml, Exception error) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Navigation Failed");
        alert.setHeaderText(null);
        alert.setContentText("Could not load screen " + fxml + ": " + error.getMessage());
        alert.showAndWait();
    }
}
