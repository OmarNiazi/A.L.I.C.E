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
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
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
    @FXML private Label titleLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label profileInitialsLabel;
    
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

    // Profile Fields
    @FXML private Label profileNameLabel;
    @FXML private Label profileUsernameLabel;
    @FXML private Label profilePkCompactLabel;
    @FXML private Label txCountHeaderLabel;
    @FXML private Label infoNameLabel;
    @FXML private Label infoUsernameLabel;
    @FXML private Label statsSignedLabel;
    @FXML private Label statsActiveLabel;
    @FXML private Label statsDeliveredLabel;
    @FXML private Label statsDamagedLabel;

    // Directory Fields
    @FXML private TextField searchField;
    @FXML private TilePane directoryTilePane;
    @FXML private Label allUsersCountLabel;
    @FXML private Label adminCountLabel;
    @FXML private Label directoryStatusLabel;
    @FXML private Label detailInitialsLabel;
    @FXML private Label detailNameLabel;
    @FXML private Label detailUsernameLabel;
    @FXML private Label detailRoleLabel;
    @FXML private Label detailPkLabel;
    @FXML private Label detailJoinedLabel;
    @FXML private Label detailTxCountLabel;
    @FXML private Label userRoleLabel;
    @FXML private VBox adminSection;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox integrityCheckItem;

    private final ApiClient apiClient = new ApiClient();

    @FXML
    public void initialize() {
        System.out.println("DashboardController: Initializing dashboard...");
        User user = AuthService.getCurrentUser();
        if (user != null) {
            String initials = getInitials(user.getFriendlyName());

            if (userNameLabel != null) userNameLabel.setText(user.getFriendlyName());
            if (statusUserLabel != null) statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
            if (userRoleLabel != null) {
                userRoleLabel.setText(user.getRole().name());
                if (user.getRole() == User.Role.SENDER) {
                    userRoleLabel.getStyleClass().removeAll("badge-accent");
                    userRoleLabel.getStyleClass().add("badge-info");
                }
            }
            if (welcomeLabel != null) welcomeLabel.setText("Welcome, " + user.getFriendlyName());
            if (userInitialsLabel != null) userInitialsLabel.setText(initials);

            if (statusWalletLabel != null) {
                String pk = user.getPublicKey();
                statusWalletLabel.setText(compactPk(pk));
            }

            // Role-based visibility adjustments for Directory/Profile sidebars
            if (user.getRole() != User.Role.ADMIN) {
                if (adminSection != null) {
                    adminSection.setVisible(false);
                    adminSection.setManaged(false);
                }
                if (acceptCustodyItem != null) {
                    acceptCustodyItem.setVisible(false);
                    acceptCustodyItem.setManaged(false);
                }
                if (integrityCheckItem != null) {
                    integrityCheckItem.setVisible(false);
                    integrityCheckItem.setManaged(false);
                }
            }

            // Set Title dynamically if on a dashboard/profile that has titleLabel
            if (titleLabel != null) {
                if (profileNameLabel != null) {
                    titleLabel.setText("A.L.I.C.E. - Profile - " + user.getFriendlyName());
                } else if (directoryTilePane != null) {
                    titleLabel.setText("A.L.I.C.E. - Directory");
                } else {
                    if (user.getRole() == User.Role.ADMIN) titleLabel.setText("A.L.I.C.E. - Administrator Console");
                    else if (user.getRole() == User.Role.SENDER) titleLabel.setText("A.L.I.C.E. - Sender Workspace");
                }
            }

            // Populate Profile if we are on profile screen
            if (profileNameLabel != null) {
                profileNameLabel.setText(user.getFriendlyName());
                profileUsernameLabel.setText("@" + user.getUsername());
                profilePkCompactLabel.setText("pk: " + compactPk(user.getPublicKey()));
                infoNameLabel.setText(user.getFriendlyName());
                infoUsernameLabel.setText("@" + user.getUsername());
                if (profileInitialsLabel != null) profileInitialsLabel.setText(initials);

                refreshProfileStats();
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
            if (user.getRole() == User.Role.ADMIN) {
                if (blockHeightLabel != null) refreshAdminDashboard();
                if (directoryTilePane != null) refreshDirectory();
            } else if (user.getRole() == User.Role.SENDER) {
                if (greetingLabel != null) refreshSenderDashboard();
                if (directoryTilePane != null) refreshDirectory();
            }
        }
    }

    private void refreshDirectory() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        new Thread(() -> {
            try {
                List<ApiClient.UserDirectoryResult> users = apiClient.getDirectory(user.getPublicKey());
                Platform.runLater(() -> updateDirectoryUI(users));
            } catch (IOException e) {
                System.err.println("Directory refresh failed: " + e.getMessage());
            }
        }).start();
    }

    private void updateDirectoryUI(List<ApiClient.UserDirectoryResult> users) {
        if (directoryTilePane == null) return;
        directoryTilePane.getChildren().clear();
        
        int admins = 0;
        for (ApiClient.UserDirectoryResult u : users) {
            if ("ADMIN".equals(u.role())) admins++;
            VBox card = createUserCard(u);
            directoryTilePane.getChildren().add(card);
        }

        if (allUsersCountLabel != null) allUsersCountLabel.setText(String.valueOf(users.size()));
        if (adminCountLabel != null) adminCountLabel.setText(String.valueOf(admins));
        if (directoryStatusLabel != null) directoryStatusLabel.setText(users.size() + " of " + users.size() + " users");

        if (!users.isEmpty()) selectUser(users.get(0));
    }

    private VBox createUserCard(ApiClient.UserDirectoryResult u) {
        VBox card = new VBox(10);
        card.getStyleClass().add("panel");
        card.setStyle("-fx-padding: 15; -fx-cursor: hand; -fx-min-width: 250; -fx-max-width: 250;");
        card.setOnMouseClicked(e -> selectUser(u));

        HBox header = new HBox(10);
        Label icon = new Label(getInitials(u.friendlyName()));
        icon.getStyleClass().add("brand-icon");
        icon.setStyle("-fx-min-width: 40; -fx-max-width: 40; -fx-min-height: 40; -fx-max-height: 40; -fx-font-size: 14px;");
        if ("ADMIN".equals(u.role())) icon.setStyle(icon.getStyle() + " -fx-background-color: -alice-accent;");
        
        VBox nameInfo = new VBox(2);
        Label name = new Label(u.friendlyName());
        name.setStyle("-fx-font-weight: bold;");
        Label username = new Label("@" + u.username());
        username.getStyleClass().add("brand-subtitle");
        nameInfo.getChildren().addAll(name, username);
        header.getChildren().addAll(icon, nameInfo);

        HBox badges = new HBox(5);
        Label roleBadge = new Label(u.role());
        roleBadge.getStyleClass().addAll("badge", "badge-accent");
        Label statusBadge = new Label("ACTIVE");
        statusBadge.getStyleClass().addAll("badge", "badge-ok");
        badges.getChildren().addAll(roleBadge, statusBadge);

        Label pkLabel = new Label("pk: " + compactPk(u.publicKey()));
        pkLabel.getStyleClass().add("mono");
        pkLabel.setStyle("-fx-font-size: 10px;");

        HBox footer = new HBox();
        Label txs = new Label(u.txCount() + " txs");
        txs.getStyleClass().add("brand-subtitle");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label date = new Label(Instant.ofEpochMilli(u.createdAt()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM dd")));
        date.getStyleClass().add("brand-subtitle");
        footer.getChildren().addAll(txs, spacer, date);

        card.getChildren().addAll(header, badges, pkLabel, footer);
        return card;
    }

    private void selectUser(ApiClient.UserDirectoryResult u) {
        if (detailNameLabel == null) return;
        detailInitialsLabel.setText(getInitials(u.friendlyName()));
        detailNameLabel.setText(u.friendlyName());
        detailUsernameLabel.setText("@" + u.username());
        detailRoleLabel.setText(u.role());
        detailPkLabel.setText(u.publicKey());
        detailJoinedLabel.setText(Instant.ofEpochMilli(u.createdAt()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM dd, yyyy")));
        detailTxCountLabel.setText(String.valueOf(u.txCount()));
    }

    private void refreshProfileStats() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        new Thread(() -> {
            try {
                ApiClient.SenderDashboardResult summary = apiClient.getSenderDashboard(user.getPublicKey());
                Platform.runLater(() -> {
                    if (txCountHeaderLabel != null) txCountHeaderLabel.setText(String.valueOf(summary.signedTxCount()));
                    if (statsSignedLabel != null) statsSignedLabel.setText(String.valueOf(summary.signedTxCount()));
                    if (statsActiveLabel != null) statsActiveLabel.setText(String.valueOf(summary.inTransit() + summary.awaitingCourier()));
                    if (statsDeliveredLabel != null) statsDeliveredLabel.setText(String.valueOf(summary.delivered()));
                    if (statsDamagedLabel != null) statsDamagedLabel.setText(String.valueOf(summary.damageReports()));
                });
            } catch (IOException e) {
                System.err.println("Profile stats refresh failed: " + e.getMessage());
            }
        }).start();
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
                         entry.assetId().substring(0, 8) + "...", entry.senderName() + " -> " + entry.receiverName(),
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
        if (summary.activeShipments() != null) {
            senderShipmentsTable.setItems(FXCollections.observableArrayList(summary.activeShipments()));
        } else {
            senderShipmentsTable.setItems(FXCollections.observableArrayList());
        }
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
                    else if ("CREATED".equals(item)) badge.getStyleClass().add("badge-info");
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

    @FXML public void onNewShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onIntegrityCheck() { nav("integrity_check.fxml"); }
    @FXML public void onManageUsers() { nav("manage_users.fxml"); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onWalletGeneration() { nav("wallet_generation.fxml"); }
    @FXML public void onAddressBook() { nav("address_book.fxml"); }
    @FXML public void onNodeSettings() { nav("node_settings.fxml"); }
    @FXML public void onProfile() { 
        User user = AuthService.getCurrentUser();
        if (user != null && user.getRole() == User.Role.ADMIN) {
            nav("admin_profile.fxml");
        } else {
            nav("profile.fxml"); 
        }
    }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }

    @FXML
    public void onDashboard() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        if (user.getRole() == User.Role.ADMIN) nav("admin_dashboard.fxml");
        else if (user.getRole() == User.Role.SENDER) nav("sender_dashboard.fxml");
    }

    private void nav(String fxml) {
        try {
            // Use the same resource resolution logic as App.loadScene
            if (App.class.getResource("/fxml/" + fxml) != null) {
                App.loadScene(fxml);
            } else {
                showPlaceholderAlert("Coming Soon", "The " + fxml + " screen is currently under development.");
            }
        } catch (Exception e) {
            System.err.println("Navigation failed for " + fxml + ": " + e.getMessage());
            e.printStackTrace();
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
        if (!blocks.isEmpty()) tipHashLabel.setText("tip -> " + blocks.get(0).hash());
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
        TableColumn<ActivityEntry, String> routeCol = new TableColumn<>("Sender -> Receiver");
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
            new ActivityEntry("#1247", "CUSTODY", "PKG-8F2A-3C19", "ahmad.kazmi -> courier.bilal", "14:18:02", "OK"),
            new ActivityEntry("#1246", "GENESIS", "PKG-A41E-77B2", "ahmad.kazmi -> recv.zara", "14:11:48", "OK")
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

    private String getInitials(String name) {
        if (name == null || name.isBlank()) return "??";
        String[] parts = name.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(parts.length, 2); i++) {
            if (!parts[i].isEmpty()) sb.append(parts[i].charAt(0));
        }
        return sb.toString().toUpperCase();
    }

    private String compactPk(String pk) {
        if (pk == null || pk.isBlank()) return "N/A";
        String trimmed = pk.trim();
        if (trimmed.length() <= 16) return trimmed;
        return trimmed.substring(0, 8) + "..." + trimmed.substring(trimmed.length() - 8);
    }

    @FXML public void onLogout() { performLogout(); }
    @FXML public void onSidebarLogout() { performLogout(); }
    @FXML public void onSidebarLogout(MouseEvent event) { performLogout(); }
    private void performLogout() { AuthService.logout(); try { App.loadScene("login.fxml"); } catch (Exception e) { e.printStackTrace(); } }

    public static class ActivityEntry {
        private final String block, type, asset, senderReceiver, timestamp, status;
        public ActivityEntry(String b, String ty, String a, String sr, String ts, String st) { this.block=b; this.type=ty; this.asset=a; this.senderReceiver=sr; this.timestamp=ts; this.status=st; }
        public String getBlock() { return block; } public String getType() { return type; } public String getAsset() { return asset; } public String getSenderReceiver() { return senderReceiver; } public String getTimestamp() { return timestamp; } public String getStatus() { return status; }
    }
}














