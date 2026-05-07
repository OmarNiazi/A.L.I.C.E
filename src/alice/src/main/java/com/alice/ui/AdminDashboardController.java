package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AdminDashboardService;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import com.alice.service.CustodyService;
import com.alice.service.IntegrityService;
import com.alice.service.ShipmentService;
import com.alice.service.UserManagementService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class AdminDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label signedInLabel;
    @FXML private Label roleLabel;
    @FXML private TextField searchField;

    @FXML private Label blockHeightLabel;
    @FXML private Label blockDeltaLabel;
    @FXML private Label activeAssetsLabel;
    @FXML private Label assetBreakdownLabel;
    @FXML private Label registeredUsersLabel;
    @FXML private Label userBreakdownLabel;
    @FXML private Label integrityLabel;
    @FXML private Label integrityDetailLabel;

    @FXML private TableView<LedgerRow> ledgerTable;
    @FXML private TableColumn<LedgerRow, String> blockColumn;
    @FXML private TableColumn<LedgerRow, String> typeColumn;
    @FXML private TableColumn<LedgerRow, String> assetColumn;
    @FXML private TableColumn<LedgerRow, String> routeColumn;
    @FXML private TableColumn<LedgerRow, String> timestampColumn;
    @FXML private TableColumn<LedgerRow, String> statusColumn;

    @FXML private HBox chainTipBox;
    @FXML private Label chainTipLabel;
    @FXML private Label databaseHealthLabel;
    @FXML private Label apiHealthLabel;
    @FXML private Label chainHealthLabel;
    @FXML private Label damageHealthLabel;

    @FXML private Region apiStatusDot;
    @FXML private Region dbStatusDot;
    @FXML private Label apiStatusLabel;
    @FXML private Label dbStatusLabel;
    @FXML private Label statusBlockLabel;
    @FXML private Label messageLabel;
    @FXML private Label clockLabel;

    private final ApiClient apiClient = new ApiClient();
    private final AdminDashboardService dashboardService = new AdminDashboardService(apiClient);
    private final UserManagementService userManagementService = new UserManagementService(apiClient);
    private final IntegrityService integrityService = new IntegrityService(apiClient);
    private final AssetQueryService assetQueryService = new AssetQueryService(apiClient);
    private final ShipmentService shipmentService = new ShipmentService(apiClient);
    private final CustodyService custodyService = new CustodyService(apiClient);

    private final ObservableList<LedgerRow> ledgerRows = FXCollections.observableArrayList();
    private ApiClient.AdminDashboardResult currentDashboard;
    private long lastApiLatencyMs;

    @FXML
    private void initialize() {
        App.getStage().setTitle("A.L.I.C.E. - Administrator Console");
        User user = AuthService.getCurrentUser();
        if (user == null) {
            showError("No active session. Please sign in again.");
            safeLoadLogin();
            return;
        }

        signedInLabel.setText(user.getFriendlyName());
        roleLabel.setText(user.getRole().name());
        avatarLabel.setText(initials(user));
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));

        setupLedgerTable();
        onRefresh();
    }

    private void setupLedgerTable() {
        ledgerTable.setItems(ledgerRows);
        ledgerTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        blockColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().block()));
        typeColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().type()));
        assetColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().asset()));
        routeColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().route()));
        timestampColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().timestamp()));
        statusColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().status()));
    }

    @FXML
    private void onRefresh() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            safeLoadLogin();
            return;
        }
        setLoading("Refreshing dashboard...");
        runTask(
            "dashboard",
            () -> {
                long started = System.nanoTime();
                ApiClient.AdminDashboardResult result = dashboardService.getDashboard(user.getPublicKey());
                lastApiLatencyMs = (System.nanoTime() - started) / 1_000_000;
                return result;
            },
            this::applyDashboard
        );
    }

    @FXML
    private void onSearch() {
        String query = searchField.getText().trim();
        if (query.isEmpty()) {
            onTrackAsset();
        } else if (looksLikeAssetId(query)) {
            loadAsset(query, true);
        } else {
            openDirectory(query);
        }
    }

    @FXML
    private void onNewShipment() {
        Dialog<ShipmentInput> dialog = new Dialog<>();
        dialog.setTitle("Initiate Shipment");
        ButtonType submit = new ButtonType("Create Shipment", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

        TextArea receiver = new TextArea();
        receiver.setPromptText("Receiver public key");
        receiver.setPrefRowCount(3);
        TextArea metadata = new TextArea("{\"item\":\"Laptop\"}");
        metadata.setPrefRowCount(4);
        TextArea privateKey = privateKeyField();

        GridPane grid = formGrid();
        grid.add(new Label("Receiver PK"), 0, 0);
        grid.add(receiver, 1, 0);
        grid.add(new Label("Metadata JSON"), 0, 1);
        grid.add(metadata, 1, 1);
        grid.add(new Label("Private key"), 0, 2);
        grid.add(privateKey, 1, 2);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(button -> button == submit
            ? new ShipmentInput(receiver.getText().trim(), metadata.getText().trim(), privateKey.getText().trim())
            : null);

        dialog.showAndWait().ifPresent(input -> {
            if (input.receiverPK().isEmpty() || input.metadataJson().isEmpty() || input.privateKey().isEmpty()) {
                showError("Receiver public key, metadata, and private key are required.");
                return;
            }
            User user = AuthService.getCurrentUser();
            runTask(
                "new-shipment",
                () -> shipmentService.initiateShipment(user, input.receiverPK(), input.metadataJson(), input.privateKey()),
                assetId -> {
                    showInfo("Shipment created", "New asset ID:\n" + assetId);
                    searchField.setText(assetId);
                    onRefresh();
                }
            );
        });
    }

    @FXML
    private void onRunIntegrityCheck() {
        User user = AuthService.getCurrentUser();
        setLoading("Running integrity check...");
        runTask(
            "integrity",
            () -> integrityService.runIntegrityCheck(user.getPublicKey()),
            result -> {
                integrityLabel.setText(result.result());
                integrityDetailLabel.setText(formatIntegrityDetail(
                    result.result(), result.blocksChecked(), result.performedAt()));
                chainHealthLabel.setText(result.blocksChecked() + " blocks verified");
                showInfo("Integrity Check", result.result() + "\n" + result.notes());
                onRefresh();
            }
        );
    }

    @FXML
    private void onManageUsers() {
        loadUsers("Manage Users", this::openManageUsersDialog);
    }

    @FXML
    private void onDirectory() {
        openDirectory(searchField.getText().trim());
    }

    @FXML
    private void onAcceptCustody() {
        Dialog<CustodyInput> dialog = new Dialog<>();
        dialog.setTitle("Accept Custody");
        ButtonType submit = new ButtonType("Accept Custody", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

        TextField assetId = new TextField();
        assetId.setPromptText("Asset ID");
        TextArea currentHolder = new TextArea();
        currentHolder.setPromptText("Current holder public key");
        currentHolder.setPrefRowCount(3);
        TextArea privateKey = privateKeyField();

        GridPane grid = formGrid();
        grid.add(new Label("Asset ID"), 0, 0);
        grid.add(assetId, 1, 0);
        grid.add(new Label("Current holder PK"), 0, 1);
        grid.add(currentHolder, 1, 1);
        grid.add(new Label("Private key"), 0, 2);
        grid.add(privateKey, 1, 2);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(button -> button == submit
            ? new CustodyInput(assetId.getText().trim(), currentHolder.getText().trim(), privateKey.getText().trim())
            : null);

        dialog.showAndWait().ifPresent(input -> {
            if (input.assetId().isEmpty() || input.currentHolderPK().isEmpty() || input.privateKey().isEmpty()) {
                showError("Asset ID, current holder public key, and private key are required.");
                return;
            }
            User user = AuthService.getCurrentUser();
            runTask(
                "custody",
                () -> custodyService.acceptCustody(
                    input.assetId(), input.currentHolderPK(), user.getPublicKey(), input.privateKey()),
                txHash -> {
                    showInfo("Custody Accepted", "Transaction hash:\n" + txHash);
                    searchField.setText(input.assetId());
                    loadAsset(input.assetId(), false);
                    onRefresh();
                }
            );
        });
    }

    @FXML
    private void onTrackAsset() {
        promptAssetId("Track Asset").ifPresent(assetId -> loadAsset(assetId, true));
    }

    @FXML
    private void onAuditTrail() {
        promptAssetId("View Audit Trail").ifPresent(assetId -> loadAsset(assetId, false));
    }

    @FXML
    private void onSystemHealth() {
        String database = currentDashboard != null ? currentDashboard.databaseName() : "unknown";
        int damaged = currentDashboard != null ? currentDashboard.pendingDamageReports() : 0;
        showInfo("System Health",
            "API: " + apiHealthLabel.getText() + "\n" +
            "Database: " + database + "\n" +
            "Chain: " + chainHealthLabel.getText() + "\n" +
            "Pending damage reports: " + damaged);
    }

    @FXML
    private void onProfile() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("My Profile");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        TextArea publicKey = new TextArea(user.getPublicKey());
        publicKey.setEditable(false);
        publicKey.setWrapText(true);
        publicKey.setPrefRowCount(4);
        Button copy = new Button("Copy Public Key");
        copy.setOnAction(event -> copyToClipboard(user.getPublicKey()));

        VBox body = new VBox(10,
            new Label(user.getFriendlyName() + " (" + user.getUsername() + ")"),
            new Label("Role: " + user.getRole().name()),
            new Label("Public key"),
            publicKey,
            copy
        );
        body.setPrefWidth(560);
        dialog.getDialogPane().setContent(body);
        dialog.showAndWait();
    }

    @FXML
    private void onLogout() {
        AuthService.logout();
        safeLoadLogin();
    }

    private void applyDashboard(ApiClient.AdminDashboardResult result) {
        currentDashboard = result;
        blockHeightLabel.setText(formatInt(result.blockHeight()));
        blockDeltaLabel.setText("+" + result.blocksToday() + " today");
        activeAssetsLabel.setText(formatInt(result.activeAssets()));
        assetBreakdownLabel.setText(result.inTransitAssets() + " in transit - " +
            result.deliveredAssets() + " delivered");
        registeredUsersLabel.setText(formatInt(result.registeredUsers()));
        userBreakdownLabel.setText(result.adminUsers() + " ADMIN - " +
            Math.max(0, result.registeredUsers() - result.adminUsers()) + " others");
        integrityLabel.setText(result.lastIntegrityResult());
        integrityDetailLabel.setText(formatIntegrityDetail(
            result.lastIntegrityResult(), result.lastIntegrityBlocks(), result.lastIntegrityAt()));
        statusBlockLabel.setText("Block height: " + formatInt(result.blockHeight()));
        databaseHealthLabel.setText(result.databaseName() + " - OK");
        apiHealthLabel.setText("B1 Basic - " + lastApiLatencyMs + "ms");
        chainHealthLabel.setText(result.lastIntegrityBlocks() + " blocks verified");
        damageHealthLabel.setText(result.pendingDamageReports() + " awaiting review");
        apiStatusLabel.setText("API: alice-api.azurewebsites.net");
        dbStatusLabel.setText("DB: " + result.databaseName());
        setDot(apiStatusDot, true);
        setDot(dbStatusDot, true);
        messageLabel.setText("Dashboard refreshed");
        clockLabel.setText(formatDateTime(System.currentTimeMillis()));

        List<ApiClient.DashboardLedgerResult> ledger = safeList(result.recentLedger());
        ledgerRows.setAll(ledger.stream().map(LedgerRow::from).collect(Collectors.toList()));
        applyChainTip(safeList(result.chainTip()));
    }

    private void applyChainTip(List<ApiClient.DashboardBlockResult> blocks) {
        chainTipBox.getChildren().clear();
        for (ApiClient.DashboardBlockResult block : blocks) {
            VBox node = new VBox(3);
            node.getStyleClass().add("chain-node");
            node.getChildren().addAll(
                new Label("#" + block.blockHeight()),
                new Label(shortHash(block.blockHash())),
                new Label(relativeTime(block.blockTimestamp()))
            );
            chainTipBox.getChildren().add(node);
        }
        if (blocks.isEmpty()) {
            chainTipLabel.setText("tip unavailable");
        } else {
            ApiClient.DashboardBlockResult tip = blocks.get(blocks.size() - 1);
            chainTipLabel.setText("tip -> " + tip.blockHash());
        }
    }

    private void loadAsset(String assetId, boolean showStatusDialog) {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        setLoading("Loading asset " + assetId + "...");
        runTask(
            "asset",
            () -> new AssetBundle(
                assetQueryService.getAssetStatus(assetId, user.getPublicKey()),
                assetQueryService.getAssetTrail(assetId, user.getPublicKey())
            ),
            bundle -> {
                List<ApiClient.AuditEntryResult> trail = safeList(bundle.trail());
                ledgerRows.setAll(trail.stream()
                    .map(entry -> LedgerRow.from(entry, assetId))
                    .collect(Collectors.toList()));
                if (bundle.status() == null) {
                    showInfo("Asset Search", "No asset found for " + assetId);
                    return;
                }
                messageLabel.setText("Loaded " + assetId);
                if (showStatusDialog) showAssetStatus(bundle.status(), trail.size());
            }
        );
    }

    private void showAssetStatus(ApiClient.AssetStatusResult status, int trailSize) {
        showInfo("Asset Status",
            "Asset: " + status.assetId() + "\n" +
            "Status: " + status.currentStatus() + "\n" +
            "Damaged: " + status.damaged() + "\n" +
            "Holder: " + status.holderName() + "\n" +
            "Sender: " + status.senderName() + "\n" +
            "Receiver: " + status.receiverName() + "\n" +
            "Audit entries: " + trailSize + "\n\n" +
            "Metadata:\n" + status.metadataJson());
    }

    private void openDirectory(String filter) {
        loadUsers("Directory", users -> openDirectoryDialog(users, filter));
    }

    private void loadUsers(String title, Consumer<List<ApiClient.ManagedUserResult>> onSuccess) {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        setLoading("Loading " + title.toLowerCase(Locale.ROOT) + "...");
        runTask(title, () -> userManagementService.listUsers(user.getPublicKey()), onSuccess);
    }

    private void openManageUsersDialog(List<ApiClient.ManagedUserResult> users) {
        ObservableList<ManagedUserRow> rows = FXCollections.observableArrayList(
            users.stream().map(ManagedUserRow::from).toList());

        TableView<ManagedUserRow> table = userTable(rows);
        ComboBox<String> roleBox = new ComboBox<>(FXCollections.observableArrayList(
            "ADMIN", "SENDER", "COURIER", "RECEIVER"));
        ComboBox<String> statusBox = new ComboBox<>(FXCollections.observableArrayList("ACTIVE", "SUSPENDED"));
        Button updateRole = new Button("Update Role");
        Button updateStatus = new Button("Update Status");

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldRow, row) -> {
            if (row != null) {
                roleBox.setValue(row.role());
                statusBox.setValue(row.status());
            }
        });
        updateRole.setOnAction(event -> updateSelectedUser(table, roleBox.getValue(), true));
        updateStatus.setOnAction(event -> updateSelectedUser(table, statusBox.getValue(), false));

        HBox controls = new HBox(8, new Label("Role"), roleBox, updateRole,
            new Label("Status"), statusBox, updateStatus);
        VBox body = new VBox(10, table, controls);
        body.setPrefSize(760, 460);

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Manage Users");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setContent(body);
        dialog.showAndWait();
    }

    private void updateSelectedUser(TableView<ManagedUserRow> table, String value, boolean roleUpdate) {
        ManagedUserRow row = table.getSelectionModel().getSelectedItem();
        if (row == null || value == null) {
            showError("Select a user and a value first.");
            return;
        }
        User user = AuthService.getCurrentUser();
        runTask(
            "update-user",
            () -> {
                if (roleUpdate) {
                    userManagementService.updateUserRole(user.getPublicKey(), row.publicKey(), value);
                } else {
                    userManagementService.updateUserStatus(user.getPublicKey(), row.publicKey(), value);
                }
                return value;
            },
            updated -> {
                showInfo("User Updated", row.username() + " updated to " + updated);
                onRefresh();
            }
        );
    }

    private void openDirectoryDialog(List<ApiClient.ManagedUserResult> users, String filter) {
        String normalized = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        ObservableList<ManagedUserRow> rows = FXCollections.observableArrayList(
            users.stream()
                .filter(user -> normalized.isBlank()
                    || user.username().toLowerCase(Locale.ROOT).contains(normalized)
                    || user.friendlyName().toLowerCase(Locale.ROOT).contains(normalized)
                    || user.publicKey().toLowerCase(Locale.ROOT).contains(normalized))
                .map(ManagedUserRow::from)
                .toList());
        TableView<ManagedUserRow> table = userTable(rows);
        Button copy = new Button("Copy Public Key");
        copy.setOnAction(event -> {
            ManagedUserRow row = table.getSelectionModel().getSelectedItem();
            if (row != null) copyToClipboard(row.publicKey());
        });

        VBox body = new VBox(10, table, copy);
        body.setPrefSize(760, 430);
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Directory");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setContent(body);
        dialog.showAndWait();
    }

    private TableView<ManagedUserRow> userTable(ObservableList<ManagedUserRow> rows) {
        TableView<ManagedUserRow> table = new TableView<>(rows);
        TableColumn<ManagedUserRow, String> username = new TableColumn<>("Username");
        username.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().username()));
        username.setPrefWidth(130);
        TableColumn<ManagedUserRow, String> name = new TableColumn<>("Name");
        name.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().friendlyName()));
        name.setPrefWidth(170);
        TableColumn<ManagedUserRow, String> role = new TableColumn<>("Role");
        role.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().role()));
        role.setPrefWidth(100);
        TableColumn<ManagedUserRow, String> status = new TableColumn<>("Status");
        status.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().status()));
        status.setPrefWidth(110);
        TableColumn<ManagedUserRow, String> publicKey = new TableColumn<>("Public key");
        publicKey.setCellValueFactory(data -> new ReadOnlyStringWrapper(shortHash(data.getValue().publicKey())));
        publicKey.setPrefWidth(220);
        table.getColumns().add(username);
        table.getColumns().add(name);
        table.getColumns().add(role);
        table.getColumns().add(status);
        table.getColumns().add(publicKey);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        return table;
    }

    private <T> void runTask(String name, Callable<T> work, Consumer<T> onSuccess) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(event -> onSuccess.accept(task.getValue()));
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            setDot(apiStatusDot, false);
            messageLabel.setText("Failed: " + name);
            showError(error != null ? error.getMessage() : "Unknown error");
        });
        Thread thread = new Thread(task, "alice-admin-" + name);
        thread.setDaemon(true);
        thread.start();
    }

    private void setLoading(String message) {
        messageLabel.setText(message);
        apiStatusLabel.setText("API: working");
        dbStatusLabel.setText("DB: working");
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("A.L.I.C.E.");
        alert.setHeaderText("Operation failed");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void safeLoadLogin() {
        Platform.runLater(() -> {
            try {
                App.loadScene("login.fxml");
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private TextArea privateKeyField() {
        TextArea privateKey = new TextArea();
        privateKey.setPromptText("Private key hex");
        privateKey.setPrefRowCount(3);
        String sessionKey = AuthService.getCurrentPrivateKey();
        if (sessionKey != null) privateKey.setText(sessionKey);
        return privateKey;
    }

    private GridPane formGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPrefWidth(620);
        return grid;
    }

    private java.util.Optional<String> promptAssetId(String title) {
        String current = searchField.getText().trim();
        TextInputDialog dialog = new TextInputDialog(looksLikeAssetId(current) ? current : "");
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText("Asset ID:");
        return dialog.showAndWait().map(String::trim).filter(value -> !value.isEmpty());
    }

    private boolean looksLikeAssetId(String value) {
        return value.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    private void copyToClipboard(String value) {
        ClipboardContent content = new ClipboardContent();
        content.putString(value);
        Clipboard.getSystemClipboard().setContent(content);
        messageLabel.setText("Copied to clipboard");
    }

    private String initials(User user) {
        String source = user.getFriendlyName() == null || user.getFriendlyName().isBlank()
            ? user.getUsername()
            : user.getFriendlyName();
        String[] parts = source.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    private String formatIntegrityDetail(String result, int blocks, long performedAt) {
        if (result == null || "NOT_RUN".equals(result)) return "not run yet";
        return formatDateTime(performedAt) + " - " + blocks + " blocks";
    }

    private String formatDateTime(long millis) {
        if (millis <= 0) return "never";
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return dateTime.format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"));
    }

    private String formatTime(long millis) {
        if (millis <= 0) return "--";
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return dateTime.format(DateTimeFormatter.ofPattern("HH:mm:ss"));
    }

    private String relativeTime(long millis) {
        if (millis <= 0) return "--";
        long delta = Math.max(0L, System.currentTimeMillis() - millis) / 60000L;
        if (delta == 0L) return "now";
        if (delta < 60L) return delta + "m ago";
        return (delta / 60L) + "h ago";
    }

    private String formatInt(int value) {
        return String.format(Locale.US, "%,d", value);
    }

    private String shortHash(String value) {
        if (value == null || value.isBlank()) return "";
        return value.length() <= 12 ? value : value.substring(0, 12) + "...";
    }

    private void setDot(Region dot, boolean ok) {
        dot.getStyleClass().removeAll("status-dot-bad", "status-dot-warn");
        if (!ok) dot.getStyleClass().add("status-dot-bad");
    }

    private <T> List<T> safeList(List<T> list) {
        return list == null ? new ArrayList<>() : list;
    }

    private record ShipmentInput(String receiverPK, String metadataJson, String privateKey) {}
    private record CustodyInput(String assetId, String currentHolderPK, String privateKey) {}
    private record AssetBundle(ApiClient.AssetStatusResult status, List<ApiClient.AuditEntryResult> trail) {}

    private record ManagedUserRow(
        String publicKey,
        String username,
        String friendlyName,
        String role,
        String status
    ) {
        static ManagedUserRow from(ApiClient.ManagedUserResult user) {
            return new ManagedUserRow(
                user.publicKey(),
                user.username(),
                user.friendlyName(),
                user.role(),
                user.accountStatus()
            );
        }
    }

    private record LedgerRow(
        String block,
        String type,
        String asset,
        String route,
        String timestamp,
        String status
    ) {
        static LedgerRow from(ApiClient.DashboardLedgerResult entry) {
            String receiver = entry.receiverName() == null || entry.receiverName().isBlank()
                ? ""
                : " -> " + entry.receiverName();
            return new LedgerRow(
                "#" + entry.blockHeight(),
                entry.txType(),
                shortAssetStatic(entry.assetId()),
                entry.senderName() + receiver,
                formatTimeStatic(entry.txTimestamp()),
                entry.status()
            );
        }

        static LedgerRow from(ApiClient.AuditEntryResult entry, String assetId) {
            String receiver = entry.receiverName() == null || entry.receiverName().isBlank()
                ? ""
                : " -> " + entry.receiverName();
            return new LedgerRow(
                "#" + entry.blockHeight(),
                entry.txType(),
                shortAssetStatic(assetId),
                entry.senderName() + receiver,
                formatTimeStatic(entry.txTimestamp()),
                "OK"
            );
        }

        private static String shortAssetStatic(String value) {
            if (value == null || value.length() < 13) return value == null ? "" : value;
            return value.substring(0, 8).toUpperCase(Locale.ROOT) + "-" +
                value.substring(value.length() - 4).toUpperCase(Locale.ROOT);
        }

        private static String formatTimeStatic(long millis) {
            if (millis <= 0) return "--";
            LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
            return dateTime.format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        }
    }
}
