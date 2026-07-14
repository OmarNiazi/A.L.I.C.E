package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AdminDashboardService;
import com.alice.service.AuthService;
import com.alice.service.CourierDashboardService;
import com.alice.service.ReceiverDashboardService;
import com.alice.service.SenderDashboardService;
import com.alice.service.UserManagementService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class ProfileController {

    @FXML private Label titleLabel;

    @FXML private Label userInitialsLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userRoleLabel;

    @FXML private HBox initiateShipmentItem;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox myShipmentsItem;
    @FXML private HBox reportDamageItem;
    @FXML private HBox integrityCheckItem;
    @FXML private VBox adminSection;

    @FXML private Label profileInitialsLabel;
    @FXML private Label profileNameLabel;
    @FXML private Label profileUsernameLabel;
    @FXML private Label profileRoleLabel;
    @FXML private Label profilePkCompactLabel;
    @FXML private Label txCountHeaderLabel;
    @FXML private Label accountStatusHeaderLabel;
    @FXML private Label memberSinceHeaderLabel;

    @FXML private Label infoNameLabel;
    @FXML private Label infoUsernameLabel;
    @FXML private Label infoRoleLabel;

    @FXML private Label keyStatusBadge;
    @FXML private Label fullPublicKeyLabel;

    @FXML private Label accountStatusLabel;
    @FXML private Label memberSinceLabel;

    @FXML private Label statsSignedLabel;
    @FXML private Label statsActiveLabel;
    @FXML private Label statsDeliveredLabel;
    @FXML private Label statsDamagedLabel;

    @FXML private Label statusWalletLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final SenderDashboardService senderDashboardService = new SenderDashboardService(apiClient);
    private final CourierDashboardService courierDashboardService = new CourierDashboardService(apiClient);
    private final ReceiverDashboardService receiverDashboardService = new ReceiverDashboardService(apiClient);
    private final AdminDashboardService adminDashboardService = new AdminDashboardService(apiClient);
    private final UserManagementService userManagementService = new UserManagementService(apiClient);

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            Platform.runLater(() -> nav("login.fxml"));
            return;
        }

        titleLabel.setText("A.L.I.C.E. - Profile - " + user.getFriendlyName());

        String initials = initials(user);
        userInitialsLabel.setText(initials);
        userNameLabel.setText(user.getFriendlyName());
        userRoleLabel.setText(user.getRole().toString());

        profileInitialsLabel.setText(initials);
        profileNameLabel.setText(user.getFriendlyName());
        profileUsernameLabel.setText("@" + user.getUsername());
        profileRoleLabel.setText(user.getRole().toString());
        profilePkCompactLabel.setText("pk: " + truncatePk(user.getPublicKey()));

        infoNameLabel.setText(user.getFriendlyName());
        infoUsernameLabel.setText("@" + user.getUsername());
        infoRoleLabel.setText(user.getRole().toString());

        fullPublicKeyLabel.setText(user.getPublicKey());

        refreshKeyStatus();

        statusWalletLabel.setText(truncatePk(user.getPublicKey()));
        statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());

        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        Platform.runLater(() -> dateTimeLabel.setText(LocalDateTime.now().format(dtf)));

        applyRoleVisibility(user.getRole());

        loadStats(user);
        loadAccountMeta(user);
    }

    private void applyRoleVisibility(User.Role role) {
        setRoleVisible(initiateShipmentItem, role == User.Role.SENDER || role == User.Role.ADMIN);
        setRoleVisible(acceptCustodyItem, role == User.Role.COURIER || role == User.Role.ADMIN);
        setRoleVisible(myShipmentsItem, role == User.Role.SENDER || role == User.Role.ADMIN);
        setRoleVisible(reportDamageItem, role == User.Role.COURIER
            || role == User.Role.RECEIVER || role == User.Role.ADMIN);
        setRoleVisible(integrityCheckItem, role == User.Role.ADMIN);
        setRoleVisible(adminSection, role == User.Role.ADMIN);
    }

    private void setRoleVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    @FXML
    public void onRefresh() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        refreshKeyStatus();
        loadStats(user);
        loadAccountMeta(user);
    }

    private void loadStats(User user) {
        Task<StatValues> task = new Task<>() {
            @Override
            protected StatValues call() throws Exception {
                return fetchStats(user);
            }
        };
        task.setOnSucceeded(e -> applyStats(task.getValue()));
        task.setOnFailed(e -> applyStats(new StatValues("--", "--", "--", "--")));
        Thread t = new Thread(task, "alice-profile-stats");
        t.setDaemon(true);
        t.start();
    }

    private StatValues fetchStats(User user) throws IOException {
        return switch (user.getRole()) {
            case SENDER -> {
                ApiClient.SenderDashboardResult r = senderDashboardService.getDashboard(user.getPublicKey());
                yield new StatValues(
                    String.valueOf(r.signedTxCount()),
                    String.valueOf(r.inTransitCount()),
                    String.valueOf(r.deliveredCount()),
                    String.valueOf(r.damageReportCount())
                );
            }
            case COURIER -> {
                ApiClient.CourierDashboardResult r = courierDashboardService.getDashboard(user.getPublicKey());
                yield new StatValues(
                    "--",
                    String.valueOf(r.heldCount()),
                    String.valueOf(r.deliveryTotalCount()),
                    String.valueOf(r.damagedCount())
                );
            }
            case RECEIVER -> {
                ApiClient.ReceiverDashboardResult r = receiverDashboardService.getDashboard(user.getPublicKey());
                yield new StatValues(
                    "--",
                    String.valueOf(r.inTransitCount()),
                    String.valueOf(r.deliveredCount()),
                    String.valueOf(r.damagedCount())
                );
            }
            case ADMIN -> {
                ApiClient.AdminDashboardResult r = adminDashboardService.getDashboard(user.getPublicKey());
                yield new StatValues(
                    "--",
                    String.valueOf(r.activeAssets()),
                    String.valueOf(r.deliveredAssets()),
                    String.valueOf(r.pendingDamageReports())
                );
            }
        };
    }

    private void applyStats(StatValues values) {
        statsSignedLabel.setText(values.signed());
        statsActiveLabel.setText(values.active());
        statsDeliveredLabel.setText(values.delivered());
        statsDamagedLabel.setText(values.damaged());
        txCountHeaderLabel.setText(values.signed());
    }

    private void loadAccountMeta(User user) {
        Task<ApiClient.ManagedUserResult> task = new Task<>() {
            @Override
            protected ApiClient.ManagedUserResult call() throws Exception {
                List<ApiClient.ManagedUserResult> users = userManagementService.listUsers(user.getPublicKey());
                return users.stream()
                    .filter(u -> u.publicKey().equals(user.getPublicKey()))
                    .findFirst()
                    .orElse(null);
            }
        };
        task.setOnSucceeded(e -> applyAccountMeta(task.getValue()));
        task.setOnFailed(e -> applyAccountMeta(null));
        Thread t = new Thread(task, "alice-profile-meta");
        t.setDaemon(true);
        t.start();
    }

    private void applyAccountMeta(ApiClient.ManagedUserResult managedUser) {
        String status = managedUser == null ? null : managedUser.accountStatus();
        applyStatusBadge(accountStatusLabel, status);
        applyStatusBadge(accountStatusHeaderLabel, status);

        String memberSince = managedUser == null || managedUser.createdAt() <= 0
            ? "--"
            : formatMemberSince(managedUser.createdAt());
        memberSinceLabel.setText(memberSince);
        memberSinceHeaderLabel.setText(memberSince);
    }

    private void applyStatusBadge(Label label, String status) {
        label.getStyleClass().removeAll("badge-ok", "badge-warn", "badge-bad", "badge-neutral");
        if ("ACTIVE".equalsIgnoreCase(status)) {
            label.getStyleClass().add("badge-ok");
        } else if (status == null) {
            label.getStyleClass().add("badge-neutral");
        } else {
            label.getStyleClass().add("badge-warn");
        }
        label.setText(status == null ? "--" : status);
    }

    @FXML
    public void onCopyPublicKey() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(user.getPublicKey());
        Clipboard.getSystemClipboard().setContent(content);
        showInfo("Copied", "Public key copied to clipboard.");
    }

    @FXML
    public void onLoadPrivateKey() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Load A.L.I.C.E. Private Key");
        chooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("A.L.I.C.E. key files", "*.key", "*.txt"),
            new FileChooser.ExtensionFilter("All files", "*.*")
        );
        File source = chooser.showOpenDialog(App.getStage());
        if (source == null) return;

        try {
            String privateKeyHex = Files.readAllLines(source.toPath()).stream()
                .map(String::trim)
                .filter(line -> line.matches("(?i)[0-9a-f]{64,}"))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No private key was found in this file."));

            if (!AuthService.privateKeyMatchesCurrentUser(privateKeyHex)) {
                throw new IllegalArgumentException("This private key does not belong to the signed-in account.");
            }

            AuthService.setSessionPrivateKey(privateKeyHex);
            refreshKeyStatus();
            showInfo("Signing Key Loaded", "The private key is available for this session only.");
        } catch (Exception e) {
            showAlert("Key Load Failed", e.getMessage());
        }
    }

    private void refreshKeyStatus() {
        String privateKey = AuthService.getCurrentPrivateKey();
        boolean keyLoaded = privateKey != null && !privateKey.isBlank();
        keyStatusBadge.getStyleClass().removeAll("badge-ok", "badge-warn", "badge-neutral");
        keyStatusBadge.getStyleClass().add(keyLoaded ? "badge-ok" : "badge-warn");
        keyStatusBadge.setText(keyLoaded ? "Key loaded" : "Key not loaded");
    }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private String truncatePk(String pk) {
        if (pk == null || pk.length() < 16) return pk;
        return pk.substring(0, 8) + "..." + pk.substring(pk.length() - 8);
    }

    private String formatMemberSince(long epochMillis) {
        LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
        return dt.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"));
    }

    private void showInfo(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private void nav(String fxml) {
        try {
            if (App.class.getResource("/fxml/" + fxml) == null) {
                showAlert("Coming Soon", "The " + fxml + " screen is not available yet.");
                return;
            }
            App.loadScene(fxml);
        } catch (Exception e) {
            showAlert("Navigation Failed", "Could not load " + fxml + ": " + e.getMessage());
        }
    }

    @FXML public void onBack() {
        User user = AuthService.getCurrentUser();
        if (user == null) { nav("login.fxml"); return; }
        switch (user.getRole()) {
            case ADMIN -> nav("admin_dashboard.fxml");
            case SENDER -> nav("sender_dashboard.fxml");
            case COURIER -> nav("courier_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
        }
    }

    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onInitiateShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onReportDamage() { nav("report_damage.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onIntegrityCheck() { nav("integrity_check.fxml"); }
    @FXML public void onManageUsers() { nav("directory.fxml"); }
    @FXML public void onSidebarLogout() { AuthService.logout(); nav("login.fxml"); }

    private record StatValues(String signed, String active, String delivered, String damaged) {}
}
