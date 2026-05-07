package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.List;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class DashboardController {

    @FXML private Label welcomeLabel;
    @FXML private Label userNameLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;
    
    // Admin Fields
    @FXML private Label blockHeightLabel;
    @FXML private Label activeAssetsLabel;
    @FXML private Label registeredUsersLabel;
    @FXML private Label integrityStatusLabel;
    @FXML private Label tipHashLabel;
    @FXML private TableView<ActivityEntry> activityTable;
    @FXML private HBox chainTipBox;

    // Sender Fields
    @FXML private Label greetingLabel;
    @FXML private Label greetingSubLabel;
    @FXML private Label totalShipmentsLabel;
    @FXML private Label inTransitLabel;
    @FXML private Label deliveredLabel;
    @FXML private Label damageReportsLabel;
    @FXML private Label walletPkLabel;
    @FXML private Label signedTxCountLabel;
    @FXML private Label statusWalletLabel;
    @FXML private TableView<ApiClient.AssetStatusResult> senderShipmentsTable;
    @FXML private TableColumn<ApiClient.AssetStatusResult, String> assetIdCol;
    @FXML private TableColumn<ApiClient.AssetStatusResult, String> receiverCol;
    @FXML private TableColumn<ApiClient.AssetStatusResult, String> holderCol;
    @FXML private TableColumn<ApiClient.AssetStatusResult, String> statusCol;
    @FXML private TableColumn<ApiClient.AssetStatusResult, String> createdCol;
    @FXML private TableColumn<ApiClient.AssetStatusResult, String> blockCol;

    private final ApiClient apiClient = new ApiClient();

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user != null) {
            if (userNameLabel != null) userNameLabel.setText(user.getFriendlyName());
            if (statusUserLabel != null) statusUserLabel.setText(user.getFriendlyName() + " · " + user.getRole());
            if (welcomeLabel != null) welcomeLabel.setText("Welcome, " + user.getFriendlyName());
            
            if (statusWalletLabel != null) {
                String pk = user.getPublicKey();
                statusWalletLabel.setText(compactPk(pk));
            }
        }

        if (dateTimeLabel != null) {
            dateTimeLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")));
        }

        // Shared Logic: setup tables
        if (activityTable != null) setupActivityTable();
        if (senderShipmentsTable != null) setupSenderTable();

        // Role-based refresh
        if (user != null) {
            if (user.getRole() == User.Role.ADMIN && blockHeightLabel != null) {
                refreshAdminDashboard();
            } else if (user.getRole() == User.Role.SENDER && greetingLabel != null) {
                refreshSenderDashboard();
            } else {
                // Fallback for others
                if (activityTable != null) populateSampleData();
                if (chainTipBox != null) setupChainTip();
            }
        }
    }

    private void refreshAdminDashboard() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        new Thread(() -> {
            try {
                ApiClient.DashboardSummaryResult summary = apiClient.getDashboardSummary(user.getPublicKey());
                Platform.runLater(() -> updateAdminUI(summary));
            } catch (IOException e) {
                System.err.println("Admin dashboard refresh failed: " + e.getMessage());
            }
        }).start();
    }

    private void refreshSenderDashboard() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        new Thread(() -> {
            try {
                ApiClient.SenderDashboardResult summary = apiClient.getSenderDashboard(user.getPublicKey());
                Platform.runLater(() -> updateSenderUI(summary, user));
            } catch (IOException e) {
                System.err.println("Sender dashboard refresh failed: " + e.getMessage());
            }
        }).start();
    }

    private void updateAdminUI(ApiClient.DashboardSummaryResult summary) {
        if (blockHeightLabel != null) blockHeightLabel.setText(String.format("%,d", summary.blockHeight()));
        if (activeAssetsLabel != null) activeAssetsLabel.setText(String.format("%,d", summary.activeAssets()));
        if (registeredUsersLabel != null) registeredUsersLabel.setText(String.format("%,d", summary.totalUsers()));
        if (integrityStatusLabel != null) {
            integrityStatusLabel.setText(summary.lastIntegrityResult());
            integrityStatusLabel.setStyle("-fx-text-fill: " + ("INTACT".equals(summary.lastIntegrityResult()) ? "-alice-good;" : "-alice-bad;"));
        }
        if (activityTable != null) {
            ObservableList<ActivityEntry> data = FXCollections.observableArrayList();
            for (ApiClient.AuditEntryResult entry : summary.recentActivity()) {
                data.add(new ActivityEntry("#" + entry.blockHeight(), entry.txType(), 
                         entry.assetId().substring(0, 8) + "...", entry.senderName() + " → " + entry.receiverName(),
                         formatTimestamp(entry.txTimestamp()), "OK"));
            }
            activityTable.setItems(data);
        }
        if (chainTipBox != null) {
            setupChainTipFromData(summary.chainTip());
        }
    }

    private void updateSenderUI(ApiClient.SenderDashboardResult summary, User user) {
        // Dynamic Greeting
        LocalTime now = LocalTime.now();
        String friendlyName = user.getFriendlyName() == null || user.getFriendlyName().isBlank() ? "Sender" : user.getFriendlyName();
        String firstName = friendlyName.split(" ")[0];
        String greeting = "Good " + (now.getHour() < 12 ? "morning" : (now.getHour() < 18 ? "afternoon" : "evening")) + ", " + firstName + ".";
        greetingLabel.setText(greeting);
        greetingSubLabel.setText("You have " + summary.inTransit() + " shipments in transit and " + summary.awaitingCourier() + " awaiting courier.");

        // Tiles
        totalShipmentsLabel.setText(String.valueOf(summary.totalShipments()));
        inTransitLabel.setText(String.valueOf(summary.inTransit()));
        deliveredLabel.setText(String.valueOf(summary.delivered()));
        damageReportsLabel.setText(String.valueOf(summary.damageReports()));

        // Wallet
        walletPkLabel.setText(user.getPublicKey() == null ? "N/A" : user.getPublicKey());
        signedTxCountLabel.setText(String.valueOf(summary.signedTxCount()));

        // Table
        senderShipmentsTable.setItems(FXCollections.observableArrayList(summary.activeShipments()));
    }

    private void setupSenderTable() {
        assetIdCol.setCellValueFactory(f -> {
            String assetId = f.getValue().assetId();
            if (assetId == null || assetId.isBlank()) return new SimpleStringProperty("N/A");
            return new SimpleStringProperty(assetId.length() > 8 ? assetId.substring(0, 8) + "..." : assetId);
        });
        receiverCol.setCellValueFactory(new PropertyValueFactory<>("receiverName"));
        holderCol.setCellValueFactory(f -> new SimpleStringProperty(f.getValue().holderName() != null ? f.getValue().holderName() : "(awaiting)"));
        statusCol.setCellValueFactory(new PropertyValueFactory<>("currentStatus"));
        
        statusCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    Label badge = new Label(item);
                    badge.getStyleClass().add("badge");
                    if ("IN_TRANSIT".equals(item)) badge.getStyleClass().add("badge-accent");
                    else if ("DELIVERED".equals(item)) badge.getStyleClass().add("badge-ok");
                    else if ("DAMAGED".equals(item)) badge.getStyleClass().add("badge-bad");
                    else badge.getStyleClass().add("badge-neutral");
                    setGraphic(badge);
                }
            }
        });

        createdCol.setCellValueFactory(f -> new SimpleStringProperty(
            Instant.ofEpochMilli(f.getValue().genesisTimestamp()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))
        ));
        blockCol.setCellValueFactory(f -> new SimpleStringProperty("#????")); // Block height not in AssetStatusResult, would need another join
    }

    // Navigation / Button Handlers
    @FXML
    public void onRefresh() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        if (user.getRole() == User.Role.ADMIN) {
            refreshAdminDashboard();
        } else if (user.getRole() == User.Role.SENDER) {
            refreshSenderDashboard();
        }
    }

    @FXML public void onNewShipment() { nav("initiate_shipment.fxml"); } // Using a more generic name for now
    @FXML public void onTrackAsset() { System.out.println("Track Asset clicked - screen not yet implemented"); }
    @FXML public void onAuditTrail() { System.out.println("Audit Trail clicked - screen not yet implemented"); }
    @FXML public void onIntegrityCheck() { System.out.println("Integrity Check clicked - screen not yet implemented"); }
    @FXML public void onManageUsers() { System.out.println("Manage Users clicked - screen not yet implemented"); }
    @FXML public void onDirectory() { System.out.println("Directory clicked - screen not yet implemented"); }
    @FXML public void onAcceptCustody() { System.out.println("Accept Custody clicked - screen not yet implemented"); }

    private void nav(String fxml) {
        try { 
            // Check if file exists in resources before loading
            if (getClass().getResource("/fxml/" + fxml) != null) {
                App.loadScene(fxml); 
            } else {
                showPlaceholderAlert("Coming Soon", "The " + fxml + " screen is currently under development.");
            }
        } catch (Exception e) { 
            System.err.println("Nav failed: " + e.getMessage()); 
        }
    }

    private void showPlaceholderAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    // ... (rest of helper methods for Admin Dashboard like setupChainTipFromData, formatTimestamp, etc.)
    
    private void setupChainTipFromData(List<ApiClient.DashboardSummaryResult.BlockResult> blocks) {
        chainTipBox.getChildren().clear();
        for (ApiClient.DashboardSummaryResult.BlockResult b : blocks) {
            VBox block = new VBox();
            block.getStyleClass().add("panel-sunken");
            block.setStyle("-fx-padding: 5; -fx-min-width: 65; -fx-alignment: center;");
            block.getChildren().addAll(new Label("#" + b.height()), new Label(b.hash().substring(0,4)+"..."), new Label(formatRelativeTime(b.timestamp())));
            chainTipBox.getChildren().add(block);
        }
        if (!blocks.isEmpty()) tipHashLabel.setText("tip → " + blocks.get(0).hash());
    }

    private void setupActivityTable() {
        if (!activityTable.getColumns().isEmpty()) {
            return;
        }
        TableColumn<ActivityEntry, String> blockCol = new TableColumn<>("Block");
        blockCol.setCellValueFactory(new PropertyValueFactory<>("block"));
        blockCol.setPrefWidth(80);
        TableColumn<ActivityEntry, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(new PropertyValueFactory<>("type"));
        typeCol.setPrefWidth(120);
        typeCol.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setGraphic(null);
                else { Label b = new Label(item); b.getStyleClass().addAll("badge", "badge-neutral"); setGraphic(b); }
            }
        });
        TableColumn<ActivityEntry, String> assetCol = new TableColumn<>("Asset");
        assetCol.setCellValueFactory(new PropertyValueFactory<>("asset"));
        assetCol.setPrefWidth(150);
        TableColumn<ActivityEntry, String> routeCol = new TableColumn<>("Sender → Receiver");
        routeCol.setCellValueFactory(new PropertyValueFactory<>("senderReceiver"));
        routeCol.setPrefWidth(350);
        TableColumn<ActivityEntry, String> timeCol = new TableColumn<>("Timestamp");
        timeCol.setCellValueFactory(new PropertyValueFactory<>("timestamp"));
        timeCol.setPrefWidth(120);
        TableColumn<ActivityEntry, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(new PropertyValueFactory<>("status"));
        statusCol.setPrefWidth(100);
        statusCol.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setGraphic(null);
                else { Label b = new Label(item); b.getStyleClass().add("badge");
                    if ("OK".equals(item)) b.getStyleClass().add("badge-ok");
                    else if ("FLAGGED".equals(item)) b.getStyleClass().add("badge-bad");
                    setGraphic(b); }
            }
        });
        activityTable.getColumns().addAll(blockCol, typeCol, assetCol, routeCol, timeCol, statusCol);
    }

    private void populateSampleData() {
        ObservableList<ActivityEntry> data = FXCollections.observableArrayList(
            new ActivityEntry("#1247", "CUSTODY", "PKG-8F2A-3C19", "ahmad.kazmi → courier.bilal", "14:18:02", "OK"),
            new ActivityEntry("#1246", "GENESIS", "PKG-A41E-77B2", "ahmad.kazmi → recv.zara", "14:11:48", "OK")
        );
        activityTable.setItems(data);
    }

    private void setupChainTip() {
        chainTipBox.getChildren().clear();
        for (int i = 0; i < 7; i++) {
            VBox block = new VBox();
            block.getStyleClass().add("panel-sunken");
            block.setStyle("-fx-padding: 5; -fx-min-width: 65; -fx-alignment: center;");
            block.getChildren().addAll(new Label("#" + (1247-i)), new Label("00ab..."), new Label(i+"m ago"));
            chainTipBox.getChildren().add(block);
        }
    }

    private String formatTimestamp(long ms) { return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm:ss")); }
    private String formatRelativeTime(long ms) { long d = System.currentTimeMillis() - ms; long m = d / 60000; return m == 0 ? "now" : m + "m ago"; }
    private String compactPk(String pk) {
        if (pk == null || pk.isBlank()) return "N/A";
        String trimmed = pk.trim();
        if (trimmed.length() <= 16) return trimmed;
        return trimmed.substring(0, 8) + "..." + trimmed.substring(trimmed.length() - 8);
    }

    @FXML public void onLogout() { performLogout(); }
    @FXML public void onSidebarLogout(MouseEvent event) { performLogout(); }
    private void performLogout() { AuthService.logout(); try { App.loadScene("login.fxml"); } catch (Exception e) { e.printStackTrace(); } }

    public static class ActivityEntry {
        private final String block, type, asset, senderReceiver, timestamp, status;
        public ActivityEntry(String b, String ty, String a, String sr, String ts, String st) { this.block=b; this.type=ty; this.asset=a; this.senderReceiver=sr; this.timestamp=ts; this.status=st; }
        public String getBlock() { return block; } public String getType() { return type; } public String getAsset() { return asset; } public String getSenderReceiver() { return senderReceiver; } public String getTimestamp() { return timestamp; } public String getStatus() { return status; }
    }
}
