package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.ReceiverDashboardService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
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

public class ReceiverDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label signedInLabel;

    @FXML private Label greetingLabel;
    @FXML private Label greetingSubtitle;

    @FXML private Label incomingCountLabel;
    @FXML private Label inTransitCountLabel;
    @FXML private Label deliveredCountLabel;
    @FXML private Label damagedCountLabel;

    @FXML private TableView<PackageRow> packagesTable;
    @FXML private TableColumn<PackageRow, String> colAssetId;
    @FXML private TableColumn<PackageRow, String> colSender;
    @FXML private TableColumn<PackageRow, String> colHolder;
    @FXML private TableColumn<PackageRow, String> colStatus;
    @FXML private TableColumn<PackageRow, String> colUpdated;
    @FXML private TableColumn<PackageRow, String> colBlock;

    // In Transit table
    @FXML private TableView<TransitRow> transitTable;
    @FXML private TableColumn<TransitRow, String> colTransitAssetId;
    @FXML private TableColumn<TransitRow, String> colTransitSender;
    @FXML private TableColumn<TransitRow, String> colTransitHolder;
    @FXML private TableColumn<TransitRow, String> colTransitStatus;
    @FXML private TableColumn<TransitRow, Void> colTransitAction;

    @FXML private Label walletKeyLabel;
    @FXML private Label walletTxCountLabel;

    @FXML private TextField searchField;

    @FXML private Region apiStatusDot;
    @FXML private Label walletStatusLabel;
    @FXML private Label userStatusLabel;
    @FXML private Label messageLabel;
    @FXML private Label clockLabel;

    private final ApiClient apiClient = new ApiClient();
    private final ReceiverDashboardService dashboardService = new ReceiverDashboardService(apiClient);

    private final ObservableList<PackageRow> packageRows = FXCollections.observableArrayList();
    private final ObservableList<TransitRow> transitRows = FXCollections.observableArrayList();

    @FXML
    private void initialize() {
        App.getStage().setTitle("A.L.I.C.E. — Receiver Workspace");
        App.getStage().setResizable(true);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            safeLoadLogin();
            return;
        }

        signedInLabel.setText(user.getFriendlyName());
        avatarLabel.setText(initials(user));
        greetingLabel.setText(greeting(user.getFriendlyName()));
        userStatusLabel.setText(user.getFriendlyName() + " · RECEIVER");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));

        String pk = user.getPublicKey();
        walletKeyLabel.setText(truncateKey(pk));
        walletStatusLabel.setText("Wallet: " + truncateKey(pk));

        setupTable();
        onRefresh();
    }

    private void setupTable() {
        packagesTable.setItems(packageRows);
        packagesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colAssetId.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().assetId()));
        colSender.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().sender()));
        colHolder.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().holder()));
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

        // Setup transit table
        transitTable.setItems(transitRows);
        transitTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colTransitAssetId.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().assetId()));
        colTransitSender.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().sender()));
        colTransitHolder.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().holder()));
        colTransitStatus.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().status()));

        // Action column with Confirm and Report buttons
        colTransitAction.setCellFactory(col -> new TableCell<>() {
            private final Button confirmBtn = new Button("Receive");
            private final Button reportBtn = new Button("Report");
            private final HBox box = new HBox(5, confirmBtn, reportBtn);
            {
                confirmBtn.setStyle("-fx-font-size: 11px;");
                reportBtn.setStyle("-fx-font-size: 11px;");
                confirmBtn.setOnAction(e -> {
                    TransitRow row = getTableView().getItems().get(getIndex());
                    if (row != null) confirmDeliveryForAsset(row.fullAssetId());
                });
                reportBtn.setOnAction(e -> {
                    TransitRow row = getTableView().getItems().get(getIndex());
                    if (row != null) reportDamageForAsset(row.fullAssetId());
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    TransitRow row = getTableView().getItems().get(getIndex());
                    reportBtn.setDisable("DAMAGED".equals(row.status()));
                    setGraphic(box);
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
        onTrackAsset();
    }

    @FXML
    private void onConfirmDelivery() {
        String current = searchField.getText() == null ? "" : searchField.getText().trim();
        openConfirmDelivery(looksLikeAssetId(current) ? current : null);
    }

    @FXML
    private void onReportDamage() {
        String current = searchField.getText() == null ? "" : searchField.getText().trim();
        openReportDamage(looksLikeAssetId(current) ? current : null);
    }

    @FXML
    private void onTrackAsset() {
        String current = searchField.getText() == null ? "" : searchField.getText().trim();
        openTrackAsset(looksLikeAssetId(current) ? current : null);
    }

    @FXML
    private void onAuditTrail() {
        String current = searchField.getText() == null ? "" : searchField.getText().trim();
        openAuditTrail(looksLikeAssetId(current) ? current : null);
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

    private void applyDashboard(ApiClient.ReceiverDashboardResult result) {
        incomingCountLabel.setText(String.valueOf(result.incomingCount()));
        inTransitCountLabel.setText(String.valueOf(result.inTransitCount()));
        deliveredCountLabel.setText(String.valueOf(result.deliveredCount()));
        damagedCountLabel.setText(String.valueOf(result.damagedCount()));

        String incomingText = result.incomingCount() == 1
            ? "1 package"
            : result.incomingCount() + " packages";
        String awaitingText = result.awaitingDeliveryCount() == 0
            ? ""
            : result.awaitingDeliveryCount() == 1
                ? " 1 awaiting delivery."
                : " " + result.awaitingDeliveryCount() + " awaiting delivery.";
        greetingSubtitle.setText("You have " + incomingText + " in total." + awaitingText);

        int txCount = result.deliveredCount() + result.damagedCount();
        walletTxCountLabel.setText(String.valueOf(txCount));

        List<ApiClient.ReceiverPackageRowResult> rows = result.recentPackages() != null
            ? result.recentPackages() : new ArrayList<>();
        packageRows.setAll(rows.stream().map(PackageRow::from).toList());

        // Both states can be finalized by the intended receiver. A damage report
        // intentionally changes IN_TRANSIT to DAMAGED before DELIVERY is signed.
        List<TransitRow> transitList = rows.stream()
            .filter(r -> "IN_TRANSIT".equals(r.currentStatus())
                || "DAMAGED".equals(r.currentStatus()))
            .map(TransitRow::from)
            .toList();
        transitRows.setAll(transitList);

        setDot(apiStatusDot, true);
        messageLabel.setText("Dashboard refreshed");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));
    }

    /**
     * Direct delivery confirmation from table row - no asset ID typing needed.
     */
    private void confirmDeliveryForAsset(String assetId) {
        openConfirmDelivery(assetId);
    }

    /**
     * Direct damage report from table row - no asset ID typing needed.
     */
    private void reportDamageForAsset(String assetId) {
        openReportDamage(assetId);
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
        Thread t = new Thread(task, "alice-receiver-" + name);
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

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception error) {
            String detail = error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
            showError("Could not load " + fxml + ": " + detail);
        }
    }

    private void openConfirmDelivery(String assetId) {
        try {
            ConfirmDeliveryController controller = App.loadScene("confirm_delivery.fxml");
            controller.setInitialAssetId(assetId);
        } catch (Exception error) {
            String detail = error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
            showError("Could not load confirm_delivery.fxml: " + detail);
        }
    }

    private void openReportDamage(String assetId) {
        try {
            ReportDamageController controller = App.loadScene("report_damage.fxml");
            controller.setInitialAssetId(assetId);
        } catch (Exception error) {
            String detail = error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
            showError("Could not load report_damage.fxml: " + detail);
        }
    }

    private void openTrackAsset(String assetId) {
        try {
            TrackAssetController controller = App.loadScene("track_asset.fxml");
            if (assetId != null && !assetId.isBlank()) controller.loadAsset(assetId);
        } catch (Exception error) {
            String detail = error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
            showError("Could not load track_asset.fxml: " + detail);
        }
    }

    private void openAuditTrail(String assetId) {
        try {
            AuditTrailController controller = App.loadScene("audit_trail.fxml");
            if (assetId != null && !assetId.isBlank()) controller.loadAsset(assetId);
        } catch (Exception error) {
            String detail = error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
            showError("Could not load audit_trail.fxml: " + detail);
        }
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

    private record PackageRow(
        String assetId,
        String fullAssetId,
        String sender,
        String holder,
        String status,
        String updated,
        String block
    ) {
        static PackageRow from(ApiClient.ReceiverPackageRowResult r) {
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
                r.currentHolderName() != null ? r.currentHolderName() : "",
                r.currentStatus() != null ? r.currentStatus() : "",
                updated,
                "#" + r.blockHeight()
            );
        }
    }

    /**
     * Row for "In Transit to You" table - includes full asset ID for action buttons.
     */
    private record TransitRow(
        String assetId,
        String sender,
        String holder,
        String status,
        String fullAssetId
    ) {
        static TransitRow from(ApiClient.ReceiverPackageRowResult r) {
            String assetShort = r.assetId() == null ? "" :
                "PKG-" + r.assetId().substring(0, 4).toUpperCase(Locale.ROOT) +
                "-" + r.assetId().substring(Math.max(0, r.assetId().length() - 4)).toUpperCase(Locale.ROOT);
            return new TransitRow(
                assetShort,
                r.senderName() != null ? r.senderName() : "",
                r.currentHolderName() != null ? r.currentHolderName() : "",
                r.currentStatus() != null ? r.currentStatus() : "",
                r.assetId()
            );
        }
    }
}
