package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.SenderDashboardService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class MyShipmentsController {

    @FXML private ComboBox<String> statusFilterCombo;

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

    @FXML private Label totalShipmentsLabel;
    @FXML private Label inTransitLabel;
    @FXML private Label deliveredLabel;
    @FXML private Label damagedLabel;

    @FXML private TableView<ShipmentRow> shipmentsTable;
    @FXML private TableColumn<ShipmentRow, String> colAssetId;
    @FXML private TableColumn<ShipmentRow, String> colReceiver;
    @FXML private TableColumn<ShipmentRow, String> colHolder;
    @FXML private TableColumn<ShipmentRow, String> colStatus;
    @FXML private TableColumn<ShipmentRow, String> colDamaged;

    @FXML private Label statusMessageLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final SenderDashboardService dashboardService = new SenderDashboardService(apiClient);

    private final ObservableList<ShipmentRow> allRows = FXCollections.observableArrayList();
    private FilteredList<ShipmentRow> filteredRows;

    @FXML
    public void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);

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
        setupTable();

        statusFilterCombo.getItems().addAll("All", "In Transit", "Delivered", "Damaged");
        statusFilterCombo.setValue("All");
        statusFilterCombo.valueProperty().addListener((obs, old, val) -> applyFilter());

        Platform.runLater(() ->
            dateTimeLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"))));

        onRefresh();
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

    private void setupTable() {
        filteredRows = new FilteredList<>(allRows, r -> true);
        shipmentsTable.setItems(filteredRows);
        shipmentsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        colAssetId.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().assetIdShort()));
        colReceiver.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().receiver()));
        colHolder.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().holder()));
        colStatus.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().status()));
        colDamaged.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().damaged() ? "YES" : "NO"));

        colAssetId.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(item);
                setStyle(empty || item == null ? "" : "-fx-font-family: 'Cascadia Mono', 'Consolas', monospace; -fx-font-size: 11.5px;");
            }
        });

        colStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); return; }
                Label badge = new Label(item);
                badge.getStyleClass().addAll("badge", statusBadgeClass(item));
                setGraphic(badge);
                setText(null);
            }
        });

        colDamaged.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); return; }
                Label badge = new Label(item);
                badge.getStyleClass().addAll("badge", "YES".equals(item) ? "badge-bad" : "badge-neutral");
                setGraphic(badge);
                setText(null);
            }
        });

        shipmentsTable.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && shipmentsTable.getSelectionModel().getSelectedItem() != null) {
                openTrackAsset(shipmentsTable.getSelectionModel().getSelectedItem().assetId());
            }
        });
    }

    private void applyFilter() {
        String selection = statusFilterCombo.getValue();
        if (selection == null) selection = "All";
        final String sel = selection;
        filteredRows.setPredicate(row -> switch (sel) {
            case "In Transit" -> "IN_TRANSIT".equals(row.status());
            case "Delivered" -> "DELIVERED".equals(row.status()) || "DELIVERED_DAMAGED".equals(row.status());
            case "Damaged" -> row.damaged();
            default -> true;
        });
    }

    @FXML
    public void onRefresh() {
        User user = AuthService.getCurrentUser();
        if (user == null) { nav("login.fxml"); return; }

        clearError();
        statusMessageLabel.setText("Loading shipments...");

        Task<ShipmentPage> task = new Task<>() {
            @Override
            protected ShipmentPage call() throws Exception {
                ApiClient.SenderDashboardResult dashboard = dashboardService.getDashboard(user.getPublicKey());
                List<ApiClient.SenderShipmentRowResult> shipments =
                    dashboardService.getShipments(user.getPublicKey());
                return new ShipmentPage(dashboard, shipments);
            }
        };

        task.setOnSucceeded(e -> {
            ShipmentPage page = task.getValue();
            ApiClient.SenderDashboardResult result = page.dashboard();
            totalShipmentsLabel.setText(String.valueOf(result.totalShipments()));
            inTransitLabel.setText(String.valueOf(result.inTransitCount()));
            deliveredLabel.setText(String.valueOf(result.deliveredCount()));
            damagedLabel.setText(String.valueOf(result.damageReportCount()));

            List<ApiClient.SenderShipmentRowResult> rows = page.shipments();
            allRows.setAll(rows == null ? List.of() : rows.stream().map(ShipmentRow::from).toList());
            applyFilter();

            statusMessageLabel.setText("Loaded " + allRows.size() + " shipment(s)");
            dateTimeLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")));
        });

        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            showError("Failed to load shipments: " + (ex != null ? ex.getMessage() : "unknown error"));
            statusMessageLabel.setText("Load failed");
        });

        Thread t = new Thread(task, "alice-my-shipments-refresh");
        t.setDaemon(true);
        t.start();
    }

    @FXML
    public void onNewShipment() {
        nav("initiate_shipment.fxml");
    }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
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

    private String statusBadgeClass(String status) {
        return switch (status) {
            case "IN_TRANSIT" -> "badge-info";
            case "CREATED" -> "badge-neutral";
            case "DELIVERED", "DELIVERED_DAMAGED" -> "badge-ok";
            case "DAMAGED" -> "badge-bad";
            default -> "badge-neutral";
        };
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
            controller.loadAsset(assetId);
        } catch (Exception e) {
            showError("Could not load Track Asset: " + e.getMessage());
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
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onReportDamage() {
        ShipmentRow selected = shipmentsTable.getSelectionModel().getSelectedItem();
        try {
            ReportDamageController controller = App.loadScene("report_damage.fxml");
            controller.setInitialAssetId(selected == null ? null : selected.assetId());
        } catch (Exception e) {
            showError("Could not load Report Damage: " + e.getMessage());
        }
    }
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

    private record ShipmentRow(
        String assetId,
        String assetIdShort,
        String receiver,
        String holder,
        String status,
        boolean damaged
    ) {
        static ShipmentRow from(ApiClient.SenderShipmentRowResult r) {
            String id = r.assetId() == null ? "" : r.assetId();
            String shortId = id.length() < 8 ? id
                : "PKG-" + id.substring(0, 4).toUpperCase(Locale.ROOT)
                    + "-" + id.substring(id.length() - 4).toUpperCase(Locale.ROOT);
            String status = r.currentStatus() != null ? r.currentStatus() : "";
            return new ShipmentRow(
                id,
                shortId,
                r.receiverName() != null ? r.receiverName() : "",
                r.currentHolderName() != null ? r.currentHolderName() : "",
                status,
                status.contains("DAMAGED")
            );
        }
    }

    private record ShipmentPage(
        ApiClient.SenderDashboardResult dashboard,
        List<ApiClient.SenderShipmentRowResult> shipments
    ) {}
}
