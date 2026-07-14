package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.UserManagementService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class DirectoryController {

    @FXML private Label titleLabel;
    @FXML private TextField searchField;
    @FXML private Label userInitialsLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userRoleLabel;
    @FXML private HBox initiateShipmentItem;
    @FXML private HBox myShipmentsItem;
    @FXML private HBox acceptCustodyItem;
    @FXML private HBox integrityCheckItem;
    @FXML private VBox adminSection;
    @FXML private Button manageUserButton;
    @FXML private Button manageSelectedButton;
    @FXML private Button shipToButton;
    @FXML private Label allUsersCountLabel;
    @FXML private Label adminCountLabel;
    @FXML private Label senderCountLabel;
    @FXML private Label courierCountLabel;
    @FXML private Label receiverCountLabel;
    @FXML private HBox allRolesFilter;
    @FXML private HBox adminRoleFilter;
    @FXML private HBox senderRoleFilter;
    @FXML private HBox courierRoleFilter;
    @FXML private HBox receiverRoleFilter;
    @FXML private HBox allStatusesFilter;
    @FXML private HBox activeStatusFilter;
    @FXML private HBox suspendedStatusFilter;
    @FXML private TilePane directoryTilePane;
    @FXML private Label detailInitialsLabel;
    @FXML private Label detailNameLabel;
    @FXML private Label detailUsernameLabel;
    @FXML private Label detailRoleLabel;
    @FXML private Label detailPkLabel;
    @FXML private Label detailJoinedLabel;
    @FXML private Label detailTxCountLabel;
    @FXML private Label detailStatusLabel;
    @FXML private Label directoryStatusLabel;
    @FXML private Label filterStatusLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;

    private final ApiClient apiClient = new ApiClient();
    private final UserManagementService userManagementService = new UserManagementService(apiClient);

    private List<ApiClient.ManagedUserResult> allUsers = List.of();
    private List<ApiClient.ManagedUserResult> filteredUsers = List.of();
    private ApiClient.ManagedUserResult selectedUser;
    private String roleFilter;
    private String statusFilter;

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            Platform.runLater(() -> nav("login.fxml"));
            return;
        }
        userNameLabel.setText(user.getFriendlyName());
        userInitialsLabel.setText(initials(user.getFriendlyName()));
        userRoleLabel.setText(user.getRole().name());
        statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
        applyRoleVisibility(user.getRole());

        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        Platform.runLater(() -> dateTimeLabel.setText(LocalDateTime.now().format(dtf)));

        searchField.textProperty().addListener((obs, old, val) -> applyFilter(val));

        loadDirectory();
    }

    private void applyRoleVisibility(User.Role role) {
        boolean isAdmin = role == User.Role.ADMIN;
        boolean canInitiate = isAdmin || role == User.Role.SENDER;
        boolean canAcceptCustody = isAdmin || role == User.Role.COURIER;

        setVisible(adminSection, isAdmin);
        setVisible(integrityCheckItem, isAdmin);
        setVisible(initiateShipmentItem, canInitiate);
        setVisible(myShipmentsItem, role == User.Role.SENDER || isAdmin);
        setVisible(acceptCustodyItem, canAcceptCustody);
        setVisible(manageUserButton, isAdmin);
        setVisible(manageSelectedButton, isAdmin);
        setVisible(shipToButton, canInitiate);
    }

    private void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    /** Applies a query supplied by the dashboard that opened this screen. */
    public void setInitialQuery(String query) {
        searchField.setText(query == null ? "" : query.trim());
        searchField.positionCaret(searchField.getText().length());
    }

    private void loadDirectory() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        directoryStatusLabel.setText("Loading directory...");
        Task<List<ApiClient.ManagedUserResult>> task = new Task<>() {
            @Override
            protected List<ApiClient.ManagedUserResult> call() throws Exception {
                return userManagementService.listUsers(user.getPublicKey());
            }
        };

        task.setOnSucceeded(e -> {
            allUsers = task.getValue() == null ? List.of() : task.getValue();
            updateRoleCounts();
            applyFilter(searchField.getText());
        });
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            showAlert("Directory Load Failed", "Could not load directory: " + (ex == null ? "unknown error" : ex.getMessage()));
        });

        Thread thread = new Thread(task, "alice-directory-load");
        thread.setDaemon(true);
        thread.start();
    }

    private void updateRoleCounts() {
        allUsersCountLabel.setText(String.valueOf(allUsers.size()));
        adminCountLabel.setText(String.valueOf(countRole("ADMIN")));
        senderCountLabel.setText(String.valueOf(countRole("SENDER")));
        courierCountLabel.setText(String.valueOf(countRole("COURIER")));
        receiverCountLabel.setText(String.valueOf(countRole("RECEIVER")));
    }

    private long countRole(String role) {
        return allUsers.stream().filter(u -> role.equals(u.role())).count();
    }

    private void applyFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ApiClient.ManagedUserResult> filtered = allUsers.stream()
            .filter(u -> q.isEmpty()
                || safeLower(u.friendlyName()).contains(q)
                || safeLower(u.username()).contains(q)
                || safeLower(u.publicKey()).contains(q))
            .filter(u -> roleFilter == null || roleFilter.equals(u.role()))
            .filter(u -> statusFilter == null || statusFilter.equals(u.accountStatus()))
            .toList();

        filteredUsers = filtered;

        populateTiles(filtered);
        directoryStatusLabel.setText(filtered.size() + " of " + allUsers.size() + " users");
        filterStatusLabel.setText("Filter: " + filterDescription());
        updateFilterStyles();

        if (filtered.isEmpty()) {
            clearDetail();
        } else {
            ApiClient.ManagedUserResult refreshedSelection = selectedUser == null
                ? null
                : filtered.stream()
                    .filter(u -> u.publicKey().equals(selectedUser.publicKey()))
                    .findFirst()
                    .orElse(null);
            selectUser(refreshedSelection != null ? refreshedSelection : filtered.get(0));
        }
    }

    private String safeLower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private String filterDescription() {
        if (roleFilter == null && statusFilter == null) return "ALL";
        if (roleFilter == null) return statusFilter;
        if (statusFilter == null) return roleFilter;
        return roleFilter + " / " + statusFilter;
    }

    private void updateFilterStyles() {
        setFilterActive(allRolesFilter, roleFilter == null);
        setFilterActive(adminRoleFilter, "ADMIN".equals(roleFilter));
        setFilterActive(senderRoleFilter, "SENDER".equals(roleFilter));
        setFilterActive(courierRoleFilter, "COURIER".equals(roleFilter));
        setFilterActive(receiverRoleFilter, "RECEIVER".equals(roleFilter));
        setFilterActive(allStatusesFilter, statusFilter == null);
        setFilterActive(activeStatusFilter, "ACTIVE".equals(statusFilter));
        setFilterActive(suspendedStatusFilter, "SUSPENDED".equals(statusFilter));
    }

    private void setFilterActive(HBox item, boolean active) {
        item.getStyleClass().remove("step-item-active");
        if (active) item.getStyleClass().add("step-item-active");
    }

    private void setRoleFilter(String role) {
        roleFilter = role;
        applyFilter(searchField.getText());
    }

    private void setStatusFilter(String status) {
        statusFilter = status;
        applyFilter(searchField.getText());
    }

    @FXML public void onFilterAllRoles() { setRoleFilter(null); }
    @FXML public void onFilterAdmins() { setRoleFilter("ADMIN"); }
    @FXML public void onFilterSenders() { setRoleFilter("SENDER"); }
    @FXML public void onFilterCouriers() { setRoleFilter("COURIER"); }
    @FXML public void onFilterReceivers() { setRoleFilter("RECEIVER"); }
    @FXML public void onFilterAllStatuses() { setStatusFilter(null); }
    @FXML public void onFilterActive() { setStatusFilter("ACTIVE"); }
    @FXML public void onFilterSuspended() { setStatusFilter("SUSPENDED"); }

    @FXML
    public void onClearFilters() {
        roleFilter = null;
        statusFilter = null;
        searchField.clear();
        applyFilter("");
    }

    private void populateTiles(List<ApiClient.ManagedUserResult> users) {
        directoryTilePane.getChildren().clear();
        for (ApiClient.ManagedUserResult u : users) {
            directoryTilePane.getChildren().add(buildCard(u));
        }
    }

    private VBox buildCard(ApiClient.ManagedUserResult u) {
        VBox card = new VBox(6);
        card.getStyleClass().add("panel");
        card.setPrefWidth(230);
        card.setStyle("-fx-padding: 12; -fx-cursor: hand;");

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label avatar = new Label(initials(u.friendlyName()));
        avatar.getStyleClass().add("brand-icon");
        avatar.setStyle("-fx-min-width: 36; -fx-max-width: 36; -fx-min-height: 36; -fx-max-height: 36; -fx-font-size: 13px;");
        VBox names = new VBox(1);
        Label name = new Label(u.friendlyName());
        name.setStyle("-fx-font-weight: bold;");
        Label username = new Label("@" + u.username());
        username.getStyleClass().add("brand-subtitle");
        names.getChildren().addAll(name, username);
        header.getChildren().addAll(avatar, names);

        HBox badges = new HBox(6);
        Label roleBadge = new Label(u.role());
        roleBadge.getStyleClass().addAll("badge", roleBadgeClass(u.role()));
        Label statusBadge = new Label(u.accountStatus());
        statusBadge.getStyleClass().addAll("badge", "ACTIVE".equals(u.accountStatus()) ? "badge-ok" : "badge-bad");
        badges.getChildren().addAll(roleBadge, statusBadge);

        Label pk = new Label("pk: " + truncatePk(u.publicKey()));
        pk.getStyleClass().add("mono");

        card.getChildren().addAll(header, badges, pk);
        card.setOnMouseClicked(e -> selectUser(u));
        return card;
    }

    private void selectUser(ApiClient.ManagedUserResult u) {
        selectedUser = u;
        detailInitialsLabel.setText(initials(u.friendlyName()));
        detailNameLabel.setText(u.friendlyName());
        detailUsernameLabel.setText("@" + u.username());
        detailRoleLabel.setText(u.role());
        detailRoleLabel.getStyleClass().setAll("badge", roleBadgeClass(u.role()));
        detailPkLabel.setText(u.publicKey());
        detailJoinedLabel.setText(formatDate(u.createdAt()));
        detailTxCountLabel.setText("-");
        detailStatusLabel.setText(u.accountStatus());
        detailStatusLabel.getStyleClass().setAll("badge", "ACTIVE".equals(u.accountStatus()) ? "badge-ok" : "badge-bad");
    }

    private void clearDetail() {
        selectedUser = null;
        detailInitialsLabel.setText("--");
        detailNameLabel.setText("-");
        detailUsernameLabel.setText("-");
        detailRoleLabel.setText("-");
        detailRoleLabel.getStyleClass().setAll("badge", "badge-neutral");
        detailPkLabel.setText("-");
        detailJoinedLabel.setText("-");
        detailTxCountLabel.setText("-");
        detailStatusLabel.setText("-");
        detailStatusLabel.getStyleClass().setAll("badge", "badge-neutral");
    }

    private String roleBadgeClass(String role) {
        if (role == null) return "badge-neutral";
        return switch (role) {
            case "ADMIN" -> "badge-accent";
            case "SENDER" -> "badge-info";
            case "COURIER" -> "badge-warn";
            case "RECEIVER" -> "badge-neutral";
            default -> "badge-neutral";
        };
    }

    private String formatDate(long millis) {
        if (millis <= 0) return "-";
        LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return dt.format(DateTimeFormatter.ofPattern("MMM d, yyyy"));
    }

    private String initials(String name) {
        if (name == null || name.isBlank()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private String truncatePk(String pk) {
        if (pk == null || pk.length() < 16) return pk;
        return pk.substring(0, 12) + "...";
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private void showInfo(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }

    @FXML
    public void onCopySelectedKey() {
        if (selectedUser == null) {
            showAlert("No User Selected", "Select a directory entry first.");
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(selectedUser.publicKey());
        Clipboard.getSystemClipboard().setContent(content);
        directoryStatusLabel.setText("Public key copied for " + selectedUser.friendlyName());
    }

    @FXML
    public void onShipToSelected() {
        if (selectedUser == null) {
            showAlert("No User Selected", "Select a directory entry first.");
            return;
        }
        if (!("RECEIVER".equals(selectedUser.role()) || "ADMIN".equals(selectedUser.role()))
                || !"ACTIVE".equals(selectedUser.accountStatus())) {
            showAlert("Receiver Required",
                "Shipments can be addressed only to an active RECEIVER or ADMIN account.");
            return;
        }
        try {
            ShipmentController controller = App.loadScene("initiate_shipment.fxml");
            controller.setReceiverPublicKey(selectedUser.publicKey());
        } catch (Exception e) {
            showAlert("Navigation Failed", "Could not open shipment form: " + e.getMessage());
        }
    }

    @FXML
    public void onExportCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Directory");
        chooser.setInitialFileName("alice-directory.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File target = chooser.showSaveDialog(App.getStage());
        if (target == null) return;

        StringBuilder csv = new StringBuilder("username,friendly_name,role,status,public_key,created_at\n");
        for (ApiClient.ManagedUserResult user : filteredUsers) {
            csv.append(csv(user.username())).append(',')
                .append(csv(user.friendlyName())).append(',')
                .append(csv(user.role())).append(',')
                .append(csv(user.accountStatus())).append(',')
                .append(csv(user.publicKey())).append(',')
                .append(user.createdAt()).append('\n');
        }
        try {
            Files.writeString(target.toPath(), csv, StandardCharsets.UTF_8);
            showInfo("Directory Exported", filteredUsers.size() + " user(s) exported to:\n" + target);
        } catch (Exception e) {
            showAlert("Export Failed", e.getMessage());
        }
    }

    private String csv(String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }

    @FXML
    public void onManageUsers() {
        User caller = AuthService.getCurrentUser();
        if (caller == null || caller.getRole() != User.Role.ADMIN) {
            showAlert("Administrator Required", "Only administrators can change user access.");
            return;
        }
        if (selectedUser == null) {
            showAlert("No User Selected", "Select a directory entry first.");
            return;
        }

        ComboBox<String> role = new ComboBox<>();
        role.getItems().addAll("ADMIN", "SENDER", "COURIER", "RECEIVER");
        role.setValue(selectedUser.role());
        ComboBox<String> status = new ComboBox<>();
        status.getItems().addAll("ACTIVE", "SUSPENDED");
        status.setValue(selectedUser.accountStatus());
        VBox content = new VBox(10,
            new Label(selectedUser.friendlyName() + " (@" + selectedUser.username() + ")"),
            new Label("Role"), role,
            new Label("Account status"), status);
        content.setPrefWidth(360);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Manage User");
        dialog.setHeaderText("Update directory access");
        ButtonType apply = new ButtonType("Apply", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(apply, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> button);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != apply) return;

        ApiClient.ManagedUserResult target = selectedUser;
        String selectedStatus = status.getValue();
        String selectedRole = role.getValue();
        directoryStatusLabel.setText("Updating " + target.username() + "...");
        Task<Void> task = new Task<>() {
            @Override protected Void call() throws Exception {
                if (!selectedStatus.equals(target.accountStatus())) {
                    userManagementService.updateUserStatus(
                        caller.getPublicKey(), target.publicKey(), selectedStatus);
                }
                if (!selectedRole.equals(target.role())) {
                    userManagementService.updateUserRole(
                        caller.getPublicKey(), target.publicKey(), selectedRole);
                }
                return null;
            }
        };
        task.setOnSucceeded(event -> loadDirectory());
        task.setOnFailed(event -> showAlert("Update Failed",
            task.getException() == null ? "Unknown error" : task.getException().getMessage()));
        Thread thread = new Thread(task, "alice-directory-update");
        thread.setDaemon(true);
        thread.start();
    }

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            showAlert("Navigation Failed", "Could not load " + fxml + ": " + e.getMessage());
        }
    }

    @FXML public void onLogout() { AuthService.logout(); nav("login.fxml"); }
    @FXML public void onSidebarLogout() { AuthService.logout(); nav("login.fxml"); }

    @FXML
    public void onDashboard() {
        User user = AuthService.getCurrentUser();
        if (user == null) { nav("login.fxml"); return; }
        switch (user.getRole()) {
            case ADMIN -> nav("admin_dashboard.fxml");
            case SENDER -> nav("sender_dashboard.fxml");
            case COURIER -> nav("courier_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
        }
    }

    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onNewShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onIntegrityCheck() { nav("integrity_check.fxml"); }
    @FXML public void onAddressBook() { nav("directory.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
}
