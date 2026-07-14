package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import com.alice.service.CourierDashboardService;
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

public class CourierDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label signedInLabel;

    @FXML private Label greetingLabel;
    @FXML private Label greetingSubtitle;

    @FXML private Label heldCountLabel;
    @FXML private Label pickupReadyLabel;
    @FXML private Label deliveredCountLabel;
    @FXML private Label damagedCountLabel;
    @FXML private Label damagedAssetLabel;

    @FXML private TableView<PackageRow> packagesTable;
    @FXML private TableColumn<PackageRow, String> colAssetId;
    @FXML private TableColumn<PackageRow, String> colSender;
    @FXML private TableColumn<PackageRow, String> colReceiver;
    @FXML private TableColumn<PackageRow, String> colStatus;
    @FXML private TableColumn<PackageRow, String> colUpdated;
    @FXML private TableColumn<PackageRow, String> colBlock;

    // Ready for Pickup table
    @FXML private TableView<PickupRow> pickupTable;
    @FXML private TableColumn<PickupRow, String> colPickupAssetId;
    @FXML private TableColumn<PickupRow, String> colPickupSender;
    @FXML private TableColumn<PickupRow, String> colPickupReceiver;
    @FXML private TableColumn<PickupRow, String> colPickupStatus;
    @FXML private TableColumn<PickupRow, Void> colPickupAction;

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
    private final CourierDashboardService dashboardService = new CourierDashboardService(apiClient);
    private final AssetQueryService assetQueryService = new AssetQueryService(apiClient);

    private final ObservableList<PackageRow> packageRows = FXCollections.observableArrayList();
    private final ObservableList<PickupRow> pickupRows = FXCollections.observableArrayList();

    @FXML
    private void initialize() {
        App.getStage().setTitle("A.L.I.C.E. — Courier Workspace");
        App.getStage().setResizable(true);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            safeLoadLogin();
            return;
        }

        signedInLabel.setText(user.getFriendlyName());
        avatarLabel.setText(initials(user));
        greetingLabel.setText(greeting(user.getFriendlyName()));
        userStatusLabel.setText(user.getFriendlyName() + " · COURIER");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));

        String pk = user.getPublicKey();
        walletKeyLabel.setText(truncateKey(pk));
        walletStatusLabel.setText("Wallet: " + truncateKey(pk));
        applyKeyStatus();

        setupTable();
        onRefresh();
    }

    private void setupTable() {
        packagesTable.setItems(packageRows);
        packagesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colAssetId.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().assetId()));
        colSender.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().sender()));
        colReceiver.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().receiver()));
        colStatus.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().status()));
        colUpdated.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().updated()));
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
        packagesTable.setOnMouseClicked(event -> {
            PackageRow row = packagesTable.getSelectionModel().getSelectedItem();
            if (event.getClickCount() == 2 && row != null && !row.fullAssetId().isBlank()) {
                openTrackAsset(row.fullAssetId());
            }
        });

        // Setup pickup table
        pickupTable.setItems(pickupRows);
        pickupTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colPickupAssetId.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().assetId()));
        colPickupSender.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().sender()));
        colPickupReceiver.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().receiver()));
        colPickupStatus.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().status()));

        // Action column with Accept button
        colPickupAction.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button("Accept");
            {
                btn.setStyle("-fx-font-size: 11px;");
                btn.setOnAction(e -> {
                    PickupRow row = getTableView().getItems().get(getIndex());
                    if (row != null) {
                        openAcceptCustody(row.fullAssetId());
                    }
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    setGraphic(btn);
                }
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
    private void onAcceptCustody() {
        PickupRow pickup = pickupTable.getSelectionModel().getSelectedItem();
        PackageRow current = packagesTable.getSelectionModel().getSelectedItem();
        String assetId = pickup != null ? pickup.fullAssetId()
            : current != null ? current.fullAssetId() : null;
        openAcceptCustody(assetId);
    }

    @FXML
    private void onReportDamage() {
        PackageRow current = packagesTable.getSelectionModel().getSelectedItem();
        String query = searchField.getText() == null ? "" : searchField.getText().trim();
        String assetId = current != null ? current.fullAssetId()
            : looksLikeAssetId(query) ? query : null;
        try {
            ReportDamageController controller = App.loadScene("report_damage.fxml");
            controller.setInitialAssetId(assetId);
        } catch (Exception e) {
            showError("Could not load Report Damage: " + e.getMessage());
        }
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

    private void openAcceptCustody(String assetId) {
        try {
            CustodyController controller = App.loadScene("accept_custody.fxml");
            if (assetId != null && !assetId.isBlank()) controller.setAssetId(assetId);
        } catch (Exception e) {
            showError("Could not load Accept Custody: " + e.getMessage());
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

    private void applyDashboard(ApiClient.CourierDashboardResult result) {
        heldCountLabel.setText(String.valueOf(result.heldCount()));
        pickupReadyLabel.setText(String.valueOf(result.pickupReadyCount()));
        deliveredCountLabel.setText(String.valueOf(result.deliveryTotalCount()));
        damagedCountLabel.setText(String.valueOf(result.damagedCount()));
        damagedAssetLabel.setText(result.latestDamagedAssetId() != null
            ? shortAsset(result.latestDamagedAssetId()) : "none");

        String heldText = result.heldCount() == 1
            ? "1 package"
            : result.heldCount() + " packages";
        String pickupText = result.pickupReadyCount() == 0
            ? ""
            : result.pickupReadyCount() == 1
                ? " 1 ready for pickup."
                : " " + result.pickupReadyCount() + " ready for pickup.";
        greetingSubtitle.setText("You are holding " + heldText + "." + pickupText);

        int txCount = result.deliveryTotalCount() + result.heldCount();
        walletTxCountLabel.setText(String.valueOf(txCount));

        List<ApiClient.CourierPackageRowResult> rows = result.recentPackages() != null
            ? result.recentPackages() : new ArrayList<>();
        packageRows.setAll(rows.stream().map(PackageRow::from).toList());

        // Populate pickup table with CREATED status packages (ready for pickup)
        List<PickupRow> pickupList = rows.stream()
            .filter(r -> "CREATED".equals(r.currentStatus()) || "AWAITING_ACCEPTANCE".equals(r.currentStatus()))
            .map(PickupRow::from)
            .toList();
        pickupRows.setAll(pickupList);

        setDot(apiStatusDot, true);
        messageLabel.setText("Dashboard refreshed");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));
    }

    private void loadAsset(String assetId, boolean showStatus) {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        setLoading("Loading asset " + assetId + "...");
        runTask("asset",
            () -> new AssetBundle(
                assetQueryService.getAssetStatus(assetId, user.getPublicKey()),
                assetQueryService.getAssetTrail(assetId, user.getPublicKey())
            ),
            bundle -> {
                if (bundle.status() == null) {
                    showInfo("Asset Search", "No asset found for " + assetId);
                    return;
                }
                messageLabel.setText("Loaded " + assetId);
                if (showStatus) showAssetStatus(bundle.status());
            }
        );
    }

    private void showAssetStatus(ApiClient.AssetStatusResult status) {
        showInfo("Asset Status",
            "Asset: "    + status.assetId()      + "\n" +
            "Status: "   + status.currentStatus() + "\n" +
            "Damaged: "  + status.damaged()       + "\n" +
            "Holder: "   + status.holderName()    + "\n" +
            "Receiver: " + status.receiverName()  + "\n\n" +
            "Metadata:\n" + status.metadataJson());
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
        Thread t = new Thread(task, "alice-courier-" + name);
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

    private void showInfo(String title, String message) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle(title); a.setHeaderText(null); a.setContentText(message);
        a.showAndWait();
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

    private String formatDate(long millis) {
        if (millis <= 0) return "--";
        LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return dt.format(DateTimeFormatter.ofPattern("MMM d, HH:mm"));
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

    private record AssetBundle(ApiClient.AssetStatusResult status, List<ApiClient.AuditEntryResult> trail) {}

    private record PackageRow(
        String assetId,
        String fullAssetId,
        String sender,
        String receiver,
        String status,
        String updated,
        String block
    ) {
        static PackageRow from(ApiClient.CourierPackageRowResult r) {
            String assetShort = r.assetId() == null ? "" :
                "PKG-" + r.assetId().substring(0, 4).toUpperCase(Locale.ROOT) +
                "-" + r.assetId().substring(Math.max(0, r.assetId().length() - 4)).toUpperCase(Locale.ROOT);
            String updated = r.lastUpdated() <= 0 ? "--" :
                LocalDateTime.ofInstant(Instant.ofEpochMilli(r.lastUpdated()), ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"));
            return new PackageRow(
                assetShort,
                r.assetId() == null ? "" : r.assetId(),
                r.senderName() != null ? r.senderName() : "",
                r.receiverName() != null ? r.receiverName() : "",
                r.currentStatus() != null ? r.currentStatus() : "",
                updated,
                "#" + r.blockHeight()
            );
        }
    }

    /**
     * Row for "Ready for Pickup" table - includes full asset ID for action button.
     */
    private record PickupRow(
        String assetId,
        String sender,
        String receiver,
        String status,
        String fullAssetId
    ) {
        static PickupRow from(ApiClient.CourierPackageRowResult r) {
            String assetShort = r.assetId() == null ? "" :
                "PKG-" + r.assetId().substring(0, 4).toUpperCase(Locale.ROOT) +
                "-" + r.assetId().substring(Math.max(0, r.assetId().length() - 4)).toUpperCase(Locale.ROOT);
            return new PickupRow(
                assetShort,
                r.senderName() != null ? r.senderName() : "",
                r.receiverName() != null ? r.receiverName() : "",
                r.currentStatus() != null ? r.currentStatus() : "",
                r.assetId()
            );
        }
    }
}
