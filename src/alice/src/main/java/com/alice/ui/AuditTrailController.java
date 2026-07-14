package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class AuditTrailController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label userRoleLabel;

    @FXML private HBox initiateShipmentItem;
    @FXML private HBox myShipmentsItem;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox reportDamageItem;
    @FXML private HBox integrityCheckItem;

    @FXML private TextField assetIdField;
    @FXML private Button loadBtn;

    @FXML private Label errorLabel;
    @FXML private Label emptyStateLabel;
    @FXML private VBox resultBox;

    @FXML private Label summaryAssetIdLabel;
    @FXML private Label summaryCountLabel;

    @FXML private TableView<AuditRow> trailTable;
    @FXML private TableColumn<AuditRow, String> colBlock;
    @FXML private TableColumn<AuditRow, String> colType;
    @FXML private TableColumn<AuditRow, String> colActors;
    @FXML private TableColumn<AuditRow, String> colTimestamp;
    @FXML private TableColumn<AuditRow, String> colTxHash;

    @FXML private Label statusMessageLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final AssetQueryService assetQueryService = new AssetQueryService(apiClient);

    private final ObservableList<AuditRow> trailRows = FXCollections.observableArrayList();
    private String lastAssetId;

    @FXML
    public void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
        resultBox.setManaged(false);
        resultBox.setVisible(false);

        setupTable();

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

    private void setupTable() {
        trailTable.setItems(trailRows);
        trailTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colBlock.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().block()));
        colType.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().type()));
        colActors.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().actors()));
        colTimestamp.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().timestamp()));
        colTxHash.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().txHash()));

        colType.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(item);
                badge.getStyleClass().addAll("badge", txTypeBadgeClass(item));
                setGraphic(badge);
            }
        });

        colTxHash.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item);
                    getStyleClass().add("mono");
                }
            }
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
    public void onLoadTrail() {
        String assetId = assetIdField.getText().trim();
        if (assetId.isEmpty()) {
            showError("Please enter an asset ID.");
            return;
        }
        performLoad(assetId);
    }

    /** Opens this screen on a specific asset and immediately loads its trail. */
    public void loadAsset(String assetId) {
        if (assetId == null || assetId.isBlank()) return;
        String normalized = assetId.trim();
        assetIdField.setText(normalized);
        performLoad(normalized);
    }

    @FXML
    public void onRefresh() {
        if (lastAssetId != null) {
            performLoad(lastAssetId);
        }
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        dateTimeLabel.setText(LocalDateTime.now().format(dtf));
    }

    private void performLoad(String assetId) {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        clearError();
        loadBtn.setDisable(true);
        statusMessageLabel.setText("Loading trail…");

        Task<List<ApiClient.AuditEntryResult>> task = new Task<>() {
            @Override
            protected List<ApiClient.AuditEntryResult> call() throws Exception {
                return assetQueryService.getAssetTrail(assetId, user.getPublicKey());
            }
        };

        task.setOnSucceeded(e -> {
            loadBtn.setDisable(false);
            lastAssetId = assetId;
            List<ApiClient.AuditEntryResult> entries = task.getValue();
            applyTrail(assetId, entries);
            statusMessageLabel.setText(entries.isEmpty()
                ? "No entries · " + assetId
                : "Loaded " + entries.size() + " entries · " + assetId);
        });

        task.setOnFailed(e -> {
            loadBtn.setDisable(false);
            hideResult();
            Throwable ex = task.getException();
            String message = ex != null ? ex.getMessage() : "Unknown error";
            showError("Failed to load audit trail: " + message);
            statusMessageLabel.setText("Error");
        });

        Thread thread = new Thread(task, "alice-audit-trail");
        thread.setDaemon(true);
        thread.start();
    }

    private void applyTrail(String assetId, List<ApiClient.AuditEntryResult> entries) {
        emptyStateLabel.setManaged(false);
        emptyStateLabel.setVisible(false);
        resultBox.setManaged(true);
        resultBox.setVisible(true);

        summaryAssetIdLabel.setText(assetId);
        summaryCountLabel.setText(entries.size() + (entries.size() == 1 ? " entry" : " entries"));

        trailRows.setAll(entries.stream().map(AuditRow::from).toList());
    }

    private void hideResult() {
        resultBox.setManaged(false);
        resultBox.setVisible(false);
        emptyStateLabel.setManaged(true);
        emptyStateLabel.setVisible(true);
        trailRows.clear();
    }

    @FXML
    public void onTrackAsset() {
        try {
            TrackAssetController controller = App.loadScene("track_asset.fxml");
            if (lastAssetId != null) controller.loadAsset(lastAssetId);
        } catch (Exception e) {
            showNavigationError("track_asset.fxml", e);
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

    private String txTypeBadgeClass(String type) {
        if (type == null) return "badge-neutral";
        return switch (type) {
            case "GENESIS" -> "badge-info";
            case "CUSTODY_TRANSFER" -> "badge-accent";
            case "DELIVERY" -> "badge-ok";
            case "DAMAGE_FLAG" -> "badge-bad";
            default -> "badge-neutral";
        };
    }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.split(" ");
        if (parts.length >= 2) return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase();
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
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

    private record AuditRow(String block, String type, String actors, String timestamp, String txHash) {
        static AuditRow from(ApiClient.AuditEntryResult entry) {
            String sender = entry.senderName() == null || entry.senderName().isBlank() ? "" : entry.senderName();
            String receiver = entry.receiverName() == null || entry.receiverName().isBlank() ? "" : entry.receiverName();
            String actors;
            if (!sender.isEmpty() && !receiver.isEmpty()) {
                actors = sender + " -> " + receiver;
            } else if (!sender.isEmpty()) {
                actors = sender;
            } else if (!receiver.isEmpty()) {
                actors = receiver;
            } else {
                actors = "-";
            }
            return new AuditRow(
                "#" + entry.blockHeight(),
                entry.txType(),
                actors,
                formatDateTime(entry.txTimestamp()),
                shortHash(entry.txHash())
            );
        }

        private static String formatDateTime(long millis) {
            if (millis <= 0) return "-";
            LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
            return dt.format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss"));
        }

        private static String shortHash(String value) {
            if (value == null || value.isBlank()) return "-";
            return value.length() <= 12 ? value : value.substring(0, 12).toLowerCase(Locale.ROOT) + "...";
        }
    }
}
