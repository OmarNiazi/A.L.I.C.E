package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import com.alice.service.DamageService;
import com.alice.service.DeliveryService;
import com.alice.service.ReceiverDashboardService;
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
import java.util.Optional;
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
    private final DeliveryService deliveryService = new DeliveryService(apiClient);
    private final DamageService damageService = new DamageService(apiClient);
    private final AssetQueryService assetQueryService = new AssetQueryService(apiClient);
    private final UserManagementService userManagementService = new UserManagementService(apiClient);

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
        String query = searchField.getText().trim();
        if (query.isEmpty()) {
            onTrackAsset();
        } else {
            loadAsset(query, true);
        }
    }

    @FXML
    private void onConfirmDelivery() {
        // Check for private key - prompt if not available
        String privateKeyCached = AuthService.getCurrentPrivateKey();
        final String privateKey;
        if (privateKeyCached == null || privateKeyCached.isEmpty()) {
            privateKey = promptForPrivateKey("Confirm Delivery");
            if (privateKey == null) return; // User cancelled
        } else {
            privateKey = privateKeyCached;
        }

        promptAssetId("Confirm Delivery (UC-05)").ifPresent(assetId -> {
            Dialog<DeliveryInput> dialog = new Dialog<>();
            dialog.setTitle("Confirm Delivery");
            ButtonType submit = new ButtonType("Confirm", ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

            TextField assetField = new TextField(assetId);
            assetField.setEditable(false);
            CheckBox damagedBox = new CheckBox("Package was damaged");

            GridPane grid = formGrid();
            grid.add(new Label("Asset ID"), 0, 0);
            grid.add(assetField, 1, 0);
            grid.add(new Label("Condition"), 0, 1);
            grid.add(damagedBox, 1, 1);
            dialog.getDialogPane().setContent(grid);
            dialog.setResultConverter(button -> button == submit
                ? new DeliveryInput(assetId, damagedBox.isSelected())
                : null);

            final String pk = privateKey;
            dialog.showAndWait().ifPresent(input -> {
                User user = AuthService.getCurrentUser();
                String deliveryStatus = input.damaged() ? "DELIVERED_DAMAGED" : "DELIVERED";
                runTask("confirm-delivery",
                    () -> deliveryService.confirmDelivery(input.assetId(), user.getPublicKey(), deliveryStatus, pk),
                    txHash -> {
                        showInfo("Delivery Confirmed", "Transaction hash:\n" + txHash);
                        onRefresh();
                    }
                );
            });
        });
    }

    @FXML
    private void onReportDamage() {
        // Check for private key - prompt if not available
        String privateKeyCached = AuthService.getCurrentPrivateKey();
        final String privateKey;
        if (privateKeyCached == null || privateKeyCached.isEmpty()) {
            privateKey = promptForPrivateKey("Report Damage");
            if (privateKey == null) return; // User cancelled
        } else {
            privateKey = privateKeyCached;
        }

        promptAssetId("Report Damage (UC-06)").ifPresent(assetId -> {
            Dialog<DamageInput> dialog = new Dialog<>();
            dialog.setTitle("Report Damage");
            ButtonType submit = new ButtonType("Report", ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

            TextField assetField = new TextField(assetId);
            assetField.setEditable(false);
            TextArea description = new TextArea();
            description.setPromptText("Describe the damage...");
            description.setPrefRowCount(4);

            GridPane grid = formGrid();
            grid.add(new Label("Asset ID"), 0, 0);
            grid.add(assetField, 1, 0);
            grid.add(new Label("Description"), 0, 1);
            grid.add(description, 1, 1);
            dialog.getDialogPane().setContent(grid);
            dialog.setResultConverter(button -> button == submit
                ? new DamageInput(assetId, description.getText().trim())
                : null);

            final String pk = privateKey;
            dialog.showAndWait().ifPresent(input -> {
                if (input.description().isEmpty()) {
                    showError("Description is required.");
                    return;
                }
                User user = AuthService.getCurrentUser();
                runTask("report-damage",
                    () -> damageService.reportDamage(input.assetId(), user.getPublicKey(), input.description(), pk),
                    txHash -> {
                        showInfo("Damage Reported", "Transaction hash:\n" + txHash);
                        onRefresh();
                    }
                );
            });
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
    private void onDirectory() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        setLoading("Loading directory...");
        runTask("directory",
            () -> userManagementService.listUsers(user.getPublicKey()),
            users -> openDirectoryDialog(users, searchField.getText().trim())
        );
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
        copy.setOnAction(e -> copyToClipboard(user.getPublicKey()));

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

        // Populate transit table with IN_TRANSIT status packages
        List<TransitRow> transitList = rows.stream()
            .filter(r -> "IN_TRANSIT".equals(r.currentStatus()))
            .map(TransitRow::from)
            .toList();
        transitRows.setAll(transitList);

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

    /**
     * Direct delivery confirmation from table row - no asset ID typing needed.
     */
    private void confirmDeliveryForAsset(String assetId) {
        // Check for private key - prompt if not available
        String privateKeyCached = AuthService.getCurrentPrivateKey();
        final String privateKey;
        if (privateKeyCached == null || privateKeyCached.isEmpty()) {
            privateKey = promptForPrivateKey("Confirm Delivery");
            if (privateKey == null) return; // User cancelled
        } else {
            privateKey = privateKeyCached;
        }

        User user = AuthService.getCurrentUser();
        if (user == null) return;

        // Show confirmation dialog
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Confirm Delivery");
        confirm.setHeaderText("Confirm receipt of " + shortAsset(assetId));
        confirm.setContentText("This will mark the package as delivered.\nWas the package damaged?");

        // Add checkbox for damage
        CheckBox damagedBox = new CheckBox("Package was damaged");
        VBox content = new VBox(10, new Label(confirm.getContentText()), damagedBox);
        confirm.getDialogPane().setContent(content);

        final String pk = privateKey;
        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.OK) {
                String deliveryStatus = damagedBox.isSelected() ? "DELIVERED_DAMAGED" : "DELIVERED";
                runTask("confirm-delivery",
                    () -> deliveryService.confirmDelivery(assetId, user.getPublicKey(), deliveryStatus, pk),
                    txHash -> {
                        showInfo("Delivery Confirmed", "Transaction hash:\n" + txHash);
                        onRefresh();
                    }
                );
            }
        });
    }

    /**
     * Direct damage report from table row - no asset ID typing needed.
     */
    private void reportDamageForAsset(String assetId) {
        // Check for private key - prompt if not available
        String privateKeyCached = AuthService.getCurrentPrivateKey();
        final String privateKey;
        if (privateKeyCached == null || privateKeyCached.isEmpty()) {
            privateKey = promptForPrivateKey("Report Damage");
            if (privateKey == null) return; // User cancelled
        } else {
            privateKey = privateKeyCached;
        }

        User user = AuthService.getCurrentUser();
        if (user == null) return;

        // Dialog for description
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Report Damage");
        dialog.setHeaderText("Report damage for " + shortAsset(assetId));
        ButtonType submit = new ButtonType("Report", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

        TextArea description = new TextArea();
        description.setPromptText("Describe the damage...");
        description.setPrefRowCount(4);

        VBox content = new VBox(10, new Label("Description:"), description);
        content.setPrefWidth(400);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> button == submit ? description.getText().trim() : null);

        final String pk = privateKey;
        dialog.showAndWait().ifPresent(desc -> {
            if (desc.isEmpty()) {
                showError("Description is required.");
                return;
            }
            runTask("report-damage",
                () -> damageService.reportDamage(assetId, user.getPublicKey(), desc, pk),
                txHash -> {
                    showInfo("Damage Reported", "Transaction hash:\n" + txHash);
                    onRefresh();
                }
            );
        });
    }

    private void openDirectoryDialog(List<ApiClient.ManagedUserResult> users, String filter) {
        String normalized = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        ObservableList<DirectoryRow> rows = FXCollections.observableArrayList(
            users.stream()
                .filter(u -> normalized.isBlank()
                    || u.username().toLowerCase(Locale.ROOT).contains(normalized)
                    || u.friendlyName().toLowerCase(Locale.ROOT).contains(normalized))
                .map(u -> new DirectoryRow(u.publicKey(), u.username(), u.friendlyName(), u.role()))
                .toList());

        TableView<DirectoryRow> table = new TableView<>(rows);
        TableColumn<DirectoryRow, String> cName = new TableColumn<>("Name");
        cName.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().friendlyName()));
        cName.setPrefWidth(160);
        TableColumn<DirectoryRow, String> cUser = new TableColumn<>("Username");
        cUser.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().username()));
        cUser.setPrefWidth(130);
        TableColumn<DirectoryRow, String> cRole = new TableColumn<>("Role");
        cRole.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().role()));
        cRole.setPrefWidth(100);
        TableColumn<DirectoryRow, String> cKey = new TableColumn<>("Public key");
        cKey.setCellValueFactory(d -> new ReadOnlyStringWrapper(truncateKey(d.getValue().publicKey())));
        cKey.setPrefWidth(200);
        table.getColumns().addAll(cName, cUser, cRole, cKey);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        Button copy = new Button("Copy Public Key");
        copy.setOnAction(e -> {
            DirectoryRow row = table.getSelectionModel().getSelectedItem();
            if (row != null) copyToClipboard(row.publicKey());
        });

        VBox body = new VBox(10, table, copy);
        body.setPrefSize(660, 400);
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Directory");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setContent(body);
        dialog.showAndWait();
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

    /**
     * Prompts user for private key if not cached. Also offers to store it for future.
     */
    private String promptForPrivateKey(String operationTitle) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Private Key Required");
        dialog.setHeaderText("Private key needed for " + operationTitle);
        ButtonType submit = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);

        TextArea keyField = new TextArea();
        keyField.setPromptText("Paste your private key hex here...");
        keyField.setPrefRowCount(3);
        keyField.setWrapText(true);

        CheckBox rememberBox = new CheckBox("Remember for future sessions (encrypted with password)");
        rememberBox.setSelected(true);

        VBox content = new VBox(10,
            new Label("Your private key is needed to sign this transaction."),
            keyField,
            rememberBox
        );
        content.setPrefWidth(500);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> {
            if (button == submit) {
                String key = keyField.getText().trim();
                if (rememberBox.isSelected() && !key.isEmpty()) {
                    AuthService.setSessionPrivateKey(key);
                }
                return key.isEmpty() ? null : key;
            }
            return null;
        });

        return dialog.showAndWait().orElse(null);
    }

    private GridPane formGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10); grid.setPrefWidth(620);
        return grid;
    }

    private java.util.Optional<String> promptAssetId(String title) {
        String current = searchField.getText().trim();
        TextInputDialog dialog = new TextInputDialog(looksLikeAssetId(current) ? current : "");
        dialog.setTitle(title); dialog.setHeaderText(null); dialog.setContentText("Asset ID:");
        return dialog.showAndWait().map(String::trim).filter(v -> !v.isEmpty());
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

    private record DeliveryInput(String assetId, boolean damaged) {}
    private record DamageInput(String assetId, String description) {}
    private record DirectoryRow(String publicKey, String username, String friendlyName, String role) {}

    private record PackageRow(
        String assetId,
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
                r.senderName() != null ? r.senderName() : "",
                r.currentHolderName() != null ? r.currentHolderName() : "",
                r.currentStatus() != null ? r.currentStatus() : "",
                updated,
                "#" + r.blockHeight()
            );
        }
    }

    private record AssetBundle(ApiClient.AssetStatusResult status, List<ApiClient.AuditEntryResult> trail) {}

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
