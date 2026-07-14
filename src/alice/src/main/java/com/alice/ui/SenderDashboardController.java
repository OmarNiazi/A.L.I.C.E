package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.SenderDashboardService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.Region;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public class SenderDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label signedInLabel;

    @FXML private Label greetingLabel;
    @FXML private Label greetingSubtitle;

    @FXML private Label totalShipmentsLabel;
    @FXML private Label inTransitLabel;
    @FXML private Label deliveredLabel;
    @FXML private Label damageCountLabel;
    @FXML private Label damageAssetLabel;

    @FXML private TableView<ShipmentRow> shipmentsTable;
    @FXML private TableColumn<ShipmentRow, String> colAssetId;
    @FXML private TableColumn<ShipmentRow, String> colReceiver;
    @FXML private TableColumn<ShipmentRow, String> colHolder;
    @FXML private TableColumn<ShipmentRow, String> colStatus;
    @FXML private TableColumn<ShipmentRow, String> colCreated;
    @FXML private TableColumn<ShipmentRow, String> colBlock;

    @FXML private Label walletKeyLabel;
    @FXML private Label walletTxCountLabel;
    @FXML private Label walletBackupLabel;

    @FXML private TextField searchField;

    @FXML private Region apiStatusDot;
    @FXML private Label walletStatusLabel;
    @FXML private Label userStatusLabel;
    @FXML private Label messageLabel;
    @FXML private Label clockLabel;

    private final ApiClient apiClient = new ApiClient();
    private final SenderDashboardService dashboardService = new SenderDashboardService(apiClient);

    private final ObservableList<ShipmentRow> shipmentRows = FXCollections.observableArrayList();

    @FXML
    private void initialize() {
        App.getStage().setTitle("A.L.I.C.E. — Sender Workspace");
        App.getStage().setResizable(true);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            safeLoadLogin();
            return;
        }

        signedInLabel.setText(user.getFriendlyName());
        avatarLabel.setText(initials(user));
        greetingLabel.setText(greeting(user.getFriendlyName()));
        userStatusLabel.setText(user.getFriendlyName() + " · SENDER");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));

        String pk = user.getPublicKey();
        walletKeyLabel.setText(truncateKey(pk));
        walletStatusLabel.setText("Wallet: " + truncateKey(pk));
        applyKeyStatus();

        setupTable();
        onRefresh();
    }

    private void setupTable() {
        shipmentsTable.setItems(shipmentRows);
        shipmentsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colAssetId.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().assetId()));
        colReceiver.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().receiver()));
        colHolder.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().holder()));
        colStatus.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().status()));
        colCreated.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().created()));
        colBlock.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().block()));

        colStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Label badge = new Label(value);
                badge.getStyleClass().add("badge");
                badge.getStyleClass().add(statusBadgeClass(value));
                setGraphic(badge);
                setText(null);
            }
        });
        shipmentsTable.setOnMouseClicked(event -> {
            ShipmentRow row = shipmentsTable.getSelectionModel().getSelectedItem();
            if (event.getClickCount() == 2 && row != null && !row.fullAssetId().isBlank()) {
                openTrackAsset(row.fullAssetId());
            }
        });
    }

    @FXML
    private void onRefresh() {
        User user = AuthService.getCurrentUser();
        if (user == null) { safeLoadLogin(); return; }
        setLoading("Refreshing dashboard...");
        runTask("dashboard",
            () -> dashboardService.getDashboard(user.getPublicKey()),
            this::applyDashboard
        );
    }

    @FXML
    private void onSearch() {
        String query = searchField.getText().trim();
        openTrackAsset(query.isEmpty() ? null : query);
    }

    @FXML
    private void onNewShipment() {
        nav("initiate_shipment.fxml");
    }

    @FXML
    private void onTrackAsset() {
        String query = searchField.getText().trim();
        openTrackAsset(looksLikeAssetId(query) ? query : null);
    }

    @FXML
    private void onAuditTrail() {
        String query = searchField.getText().trim();
        openAuditTrail(looksLikeAssetId(query) ? query : null);
    }

    @FXML
    private void onDirectory() {
        nav("directory.fxml");
    }

    @FXML
    private void onProfile() {
        nav("profile.fxml");
    }

    @FXML
    private void onMyShipments() {
        nav("my_shipments.fxml");
    }

    @FXML
    private void onLogout() {
        AuthService.logout();
        safeLoadLogin();
    }

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            showError("Could not load screen " + fxml + ": " + e.getMessage());
        }
    }

    private void openTrackAsset(String assetId) {
        try {
            TrackAssetController controller = App.loadScene("track_asset.fxml");
            if (assetId != null && !assetId.isBlank()) controller.loadAsset(assetId);
        } catch (Exception e) {
            showError("Could not load Track Asset: " + e.getMessage());
        }
    }

    private void openAuditTrail(String assetId) {
        try {
            AuditTrailController controller = App.loadScene("audit_trail.fxml");
            if (assetId != null && !assetId.isBlank()) controller.loadAsset(assetId);
        } catch (Exception e) {
            showError("Could not load Audit Trail: " + e.getMessage());
        }
    }

    private void applyKeyStatus() {
        boolean loaded = AuthService.getCurrentPrivateKey() != null
            && !AuthService.getCurrentPrivateKey().isBlank();
        walletBackupLabel.setText(loaded ? "LOADED" : "NOT LOADED");
        walletBackupLabel.getStyleClass().removeAll("badge-ok", "badge-warn", "badge-neutral");
        walletBackupLabel.getStyleClass().add(loaded ? "badge-ok" : "badge-warn");
    }

    private void applyDashboard(ApiClient.SenderDashboardResult result) {
        totalShipmentsLabel.setText(String.valueOf(result.totalShipments()));
        inTransitLabel.setText(String.valueOf(result.inTransitCount()));
        deliveredLabel.setText(String.valueOf(result.deliveredCount()));
        damageCountLabel.setText(String.valueOf(result.damageReportCount()));
        damageAssetLabel.setText(result.damageReportAssetId() != null
            ? shortAsset(result.damageReportAssetId()) : "none");

        String inTransitText = result.inTransitCount() == 1
            ? "1 shipment in transit"
            : result.inTransitCount() + " shipments in transit";
        String awaitingText = result.awaitingAcceptanceCount() == 1
            ? " and 1 awaiting acceptance by a courier."
            : " and " + result.awaitingAcceptanceCount() + " awaiting acceptance by a courier.";
        greetingSubtitle.setText("You have " + inTransitText + awaitingText);

        walletTxCountLabel.setText(String.valueOf(result.signedTxCount()));

        List<ApiClient.SenderShipmentRowResult> rows = result.recentShipments() != null
            ? result.recentShipments() : new ArrayList<>();
        shipmentRows.setAll(rows.stream().map(ShipmentRow::from).toList());

        setDot(apiStatusDot, true);
        messageLabel.setText("Dashboard refreshed");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));
    }

    private <T> void runTask(String name, Callable<T> work, Consumer<T> onSuccess) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return work.call(); }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> {
            Throwable err = task.getException();
            setDot(apiStatusDot, false);
            messageLabel.setText("Failed: " + name);
            showError(err != null ? err.getMessage() : "Unknown error");
        });
        Thread t = new Thread(task, "alice-sender-" + name);
        t.setDaemon(true);
        t.start();
    }

    private void setLoading(String message) {
        messageLabel.setText(message);
    }

    private void setDot(Region dot, boolean ok) {
        dot.getStyleClass().removeAll("status-dot-bad", "status-dot-warn");
        if (!ok) dot.getStyleClass().add("status-dot-bad");
    }

    private void safeLoadLogin() {
        Platform.runLater(() -> {
            try { App.loadScene("login.fxml"); } catch (Exception e) { e.printStackTrace(); }
        });
    }

    private void showError(String message) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle("A.L.I.C.E."); a.setHeaderText("Operation failed"); a.setContentText(message);
        a.showAndWait();
    }

    private boolean looksLikeAssetId(String value) {
        return value.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    private String initials(User user) {
        String source = user.getFriendlyName() == null || user.getFriendlyName().isBlank()
            ? user.getUsername() : user.getFriendlyName();
        String[] parts = source.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    private String greeting(String name) {
        int hour = LocalDateTime.now().getHour();
        String timeOfDay = hour < 12 ? "morning" : hour < 17 ? "afternoon" : "evening";
        String first = name != null && !name.isBlank() ? name.trim().split("\\s+")[0] : name;
        return "Good " + timeOfDay + ", " + first + ".";
    }

    private String truncateKey(String key) {
        if (key == null || key.length() < 16) return key == null ? "" : key;
        return key.substring(0, 8) + "..." + key.substring(key.length() - 8);
    }

    private String shortAsset(String assetId) {
        if (assetId == null || assetId.length() < 13) return assetId == null ? "" : assetId;
        return "PKG-" + assetId.substring(0, 4).toUpperCase(Locale.ROOT) +
               "-" + assetId.substring(assetId.length() - 4).toUpperCase(Locale.ROOT);
    }

    private String formatDateTime(long millis) {
        if (millis <= 0) return "--";
        LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return dt.format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"));
    }

    private String statusBadgeClass(String status) {
        return switch (status) {
            case "IN_TRANSIT"        -> "badge-info";
            case "CREATED"           -> "badge-neutral";
            case "DELIVERED",
                 "DELIVERED_DAMAGED" -> "badge-ok";
            case "DAMAGED"           -> "badge-bad";
            default                  -> "badge-neutral";
        };
    }

    private record ShipmentRow(
        String assetId,
        String fullAssetId,
        String receiver,
        String holder,
        String status,
        String created,
        String block
    ) {
        static ShipmentRow from(ApiClient.SenderShipmentRowResult r) {
            String assetShort = r.assetId() == null ? "" :
                "PKG-" + r.assetId().substring(0, 4).toUpperCase(Locale.ROOT) +
                "-" + r.assetId().substring(Math.max(0, r.assetId().length() - 4)).toUpperCase(Locale.ROOT);
            String created = r.genesisTimestamp() <= 0 ? "--" :
                LocalDateTime.ofInstant(Instant.ofEpochMilli(r.genesisTimestamp()), ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"));
            return new ShipmentRow(
                assetShort,
                r.assetId() == null ? "" : r.assetId(),
                r.receiverName() != null ? r.receiverName() : "",
                r.currentHolderName() != null ? r.currentHolderName() : "",
                r.currentStatus() != null ? r.currentStatus() : "",
                created,
                "#" + r.blockHeight()
            );
        }
    }
}
