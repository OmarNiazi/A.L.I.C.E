package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AdminDashboardService;
import com.alice.service.AuthService;
import com.alice.service.IntegrityService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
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

public class IntegrityCheckController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label statusIconLabel;
    @FXML private Label statusHeaderLabel;
    @FXML private Label statusSubLabel;
    @FXML private ProgressBar progressBar;
    @FXML private Label progressPercentLabel;
    @FXML private Label endBlockLabel;
    @FXML private Label blocksCheckedLabel;
    @FXML private Label startTimeLabel;
    @FXML private Label elapsedLabel;
    @FXML private Label chainGroupTitle;
    @FXML private HBox chainTipBox;
    @FXML private TableView<HistoryRow> historyTable;
    @FXML private TableColumn<HistoryRow, String> colPerformedAt;
    @FXML private TableColumn<HistoryRow, String> colPerformedBy;
    @FXML private TableColumn<HistoryRow, String> colBlocksChecked;
    @FXML private TableColumn<HistoryRow, String> colResult;
    @FXML private TableColumn<HistoryRow, String> colNotes;
    @FXML private Button runCheckBtn;
    @FXML private Label statusMessageLabel;
    @FXML private Label statusBlocksLabel;

    private final ApiClient apiClient = new ApiClient();
    private final IntegrityService integrityService = new IntegrityService(apiClient);
    private final AdminDashboardService dashboardService = new AdminDashboardService(apiClient);
    private final ObservableList<HistoryRow> historyRows = FXCollections.observableArrayList();

    private int currentBlockHeight;
    private long checkStartedAt;

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            Platform.runLater(() -> nav("login.fxml"));
            return;
        }
        if (user.getRole() != User.Role.ADMIN) {
            Platform.runLater(() -> {
                showError("Integrity checks require the ADMIN role.");
                onBack();
            });
            return;
        }

        userNameLabel.setText(user.getFriendlyName());
        userInitialsLabel.setText(initials(user.getFriendlyName()));
        statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
        setupHistoryTable();
        loadInitialData();
    }

    private void setupHistoryTable() {
        historyTable.setItems(historyRows);
        colPerformedAt.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().performedAt()));
        colPerformedBy.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().performedBy()));
        colBlocksChecked.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().blocksChecked()));
        colResult.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().result()));
        colNotes.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().notes()));
        colResult.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String result, boolean empty) {
                super.updateItem(result, empty);
                setText(null);
                if (empty || result == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(result);
                badge.getStyleClass().addAll("badge",
                    "INTACT".equals(result) ? "badge-ok" : "badge-bad");
                setGraphic(badge);
            }
        });
    }

    private void loadInitialData() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        statusMessageLabel.setText("Loading ledger state...");
        Task<InitialData> task = new Task<>() {
            @Override
            protected InitialData call() throws Exception {
                return new InitialData(
                    dashboardService.getDashboard(user.getPublicKey()),
                    integrityService.getHistory(user.getPublicKey()));
            }
        };
        task.setOnSucceeded(event -> {
            applyDashboard(task.getValue().dashboard());
            applyHistory(task.getValue().history());
            statusMessageLabel.setText("Ready");
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            statusMessageLabel.setText("Load failed");
            showError("Could not load integrity data: "
                + (error == null ? "unknown error" : error.getMessage()));
        });
        start(task, "alice-integrity-initial");
    }

    private void applyDashboard(ApiClient.AdminDashboardResult result) {
        currentBlockHeight = result.blockHeight();
        statusBlocksLabel.setText("Blocks: " + String.format("%,d", currentBlockHeight));
        endBlockLabel.setText("block " + String.format("%,d", currentBlockHeight));
        blocksCheckedLabel.setText("0 / " + String.format("%,d", currentBlockHeight));

        List<ApiClient.DashboardBlockResult> blocks = result.chainTip() == null
            ? List.of() : result.chainTip();
        int firstHeight = blocks.isEmpty() ? 0 : blocks.get(0).blockHeight();
        chainGroupTitle.setText("HASH CHAIN - TIP REGION (" + firstHeight
            + " - " + currentBlockHeight + ")");
        populateChainTip(blocks);

        if (result.lastIntegrityResult() != null && !result.lastIntegrityResult().isBlank()) {
            applyResult(new ApiClient.IntegrityCheckResult(
                result.lastIntegrityResult(),
                result.lastIntegrityBlocks(),
                null,
                null,
                result.lastIntegrityAt()));
        }
    }

    private void populateChainTip(List<ApiClient.DashboardBlockResult> blocks) {
        chainTipBox.getChildren().clear();
        for (ApiClient.DashboardBlockResult block : blocks) {
            VBox card = new VBox(2);
            card.getStyleClass().addAll("chain-node", "chain-node-verified");
            Label height = new Label("#" + block.blockHeight());
            height.setStyle("-fx-font-weight: bold;");
            Label hash = new Label(shortHash(block.blockHash()));
            hash.getStyleClass().add("mono");
            Label verified = new Label("OK verified");
            verified.getStyleClass().add("mono");
            verified.setStyle("-fx-font-size: 9px; -fx-text-fill: -alice-good;");
            card.getChildren().addAll(height, hash, verified);
            chainTipBox.getChildren().add(card);
        }
        if (blocks.isEmpty()) {
            chainTipBox.getChildren().add(new Label("No blocks are currently available."));
        }
    }

    @FXML
    public void onRunCheck() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        runCheckBtn.setDisable(true);
        statusIconLabel.setText("...");
        statusHeaderLabel.setText("Verifying the ledger...");
        statusSubLabel.setText("The API is recomputing every transaction, Merkle root, and block link.");
        statusMessageLabel.setText("Integrity check running");
        progressBar.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
        progressPercentLabel.setText("working");
        checkStartedAt = System.currentTimeMillis();
        startTimeLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));

        Task<ApiClient.IntegrityCheckResult> task = new Task<>() {
            @Override
            protected ApiClient.IntegrityCheckResult call() throws Exception {
                return integrityService.runIntegrityCheck(user.getPublicKey());
            }
        };
        task.setOnSucceeded(event -> {
            runCheckBtn.setDisable(false);
            ApiClient.IntegrityCheckResult result = task.getValue();
            finishProgress(result.blocksChecked());
            applyResult(result);
            loadHistory();
        });
        task.setOnFailed(event -> {
            runCheckBtn.setDisable(false);
            progressBar.setProgress(0);
            progressPercentLabel.setText("failed");
            elapsedLabel.setText(formatElapsed());
            statusIconLabel.setText("!");
            statusHeaderLabel.setText("Integrity check failed to complete.");
            statusSubLabel.setText("No integrity conclusion was recorded.");
            statusMessageLabel.setText("Integrity check failed");
            Throwable error = task.getException();
            showError(error == null ? "Unknown integrity-check error" : error.getMessage());
        });
        start(task, "alice-integrity-check");
    }

    private void finishProgress(int checked) {
        progressBar.setProgress(1);
        progressPercentLabel.setText("100%");
        blocksCheckedLabel.setText(String.format("%,d", checked) + " / "
            + String.format("%,d", currentBlockHeight));
        elapsedLabel.setText(formatElapsed());
    }

    private void applyResult(ApiClient.IntegrityCheckResult result) {
        String outcome = result.result();
        if ("INTACT".equals(outcome)) {
            statusIconLabel.setText("OK");
            statusIconLabel.setStyle("-fx-text-fill: -alice-good; -fx-font-size: 32px;");
            statusHeaderLabel.setText("Ledger is INTACT.");
            statusSubLabel.setText("All transaction hashes, Merkle roots, block hashes, and links verified.");
            statusMessageLabel.setText("Integrity check passed");
            return;
        }

        statusIconLabel.setText("!");
        statusIconLabel.setStyle("-fx-text-fill: -alice-bad; -fx-font-size: 32px;");
        statusHeaderLabel.setText("Ledger result: " + (outcome == null ? "UNKNOWN" : outcome));
        Integer mismatch = result.mismatchedBlockHeight();
        String location = mismatch == null ? "" : " at block #" + mismatch;
        String notes = result.notes() == null || result.notes().isBlank()
            ? "Review the integrity log for details."
            : result.notes();
        statusSubLabel.setText(notes + location);
        statusMessageLabel.setText("Integrity issue detected");
        if (mismatch != null) updateChainTipWithError(mismatch);
    }

    private void updateChainTipWithError(int errorHeight) {
        for (javafx.scene.Node node : chainTipBox.getChildren()) {
            if (!(node instanceof VBox card) || card.getChildren().size() < 3) continue;
            Label heightLabel = (Label) card.getChildren().get(0);
            int height = Integer.parseInt(heightLabel.getText().substring(1));
            if (height < errorHeight) continue;
            card.getStyleClass().remove("chain-node-verified");
            if (!card.getStyleClass().contains("chain-node-error")) {
                card.getStyleClass().add("chain-node-error");
            }
            Label verified = (Label) card.getChildren().get(2);
            verified.setText("X affected");
            verified.setStyle("-fx-text-fill: -alice-bad; -fx-font-size: 9px;");
        }
    }

    @FXML
    public void onViewHistory() {
        loadHistory();
        historyTable.requestFocus();
    }

    private void loadHistory() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;
        Task<List<ApiClient.IntegrityHistoryResult>> task = new Task<>() {
            @Override
            protected List<ApiClient.IntegrityHistoryResult> call() throws Exception {
                return integrityService.getHistory(user.getPublicKey());
            }
        };
        task.setOnSucceeded(event -> applyHistory(task.getValue()));
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            showError("Could not refresh integrity history: "
                + (error == null ? "unknown error" : error.getMessage()));
        });
        start(task, "alice-integrity-history");
    }

    private void applyHistory(List<ApiClient.IntegrityHistoryResult> results) {
        List<ApiClient.IntegrityHistoryResult> safe = results == null ? List.of() : results;
        historyRows.setAll(safe.stream().map(HistoryRow::from).toList());
    }

    @FXML
    public void onExportReport() {
        if (historyRows.isEmpty()) {
            showError("There is no integrity history to export.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Integrity History");
        chooser.setInitialFileName("alice-integrity-history.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File file = chooser.showSaveDialog(App.getStage());
        if (file == null) return;
        try {
            StringBuilder csv = new StringBuilder("performed_at,performed_by,blocks_checked,result,notes\n");
            for (HistoryRow row : historyRows) {
                csv.append(csv(row.performedAt())).append(',')
                    .append(csv(row.performedBy())).append(',')
                    .append(csv(row.blocksChecked())).append(',')
                    .append(csv(row.result())).append(',')
                    .append(csv(row.notes())).append('\n');
            }
            Files.writeString(file.toPath(), csv, StandardCharsets.UTF_8);
            statusMessageLabel.setText("Exported " + historyRows.size() + " integrity records");
        } catch (Exception e) {
            showError("Could not export report: " + e.getMessage());
        }
    }

    @FXML public void onNodeSettings() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Node Settings");
        alert.setHeaderText("No peer-node configuration is required");
        alert.setContentText("A.L.I.C.E. uses the central alice-api and Azure SQL deployment. "
            + "Peer synchronization is intentionally outside the base implementation.");
        alert.showAndWait();
    }

    private String formatElapsed() {
        return String.format(Locale.ROOT, "%.2fs",
            (System.currentTimeMillis() - checkStartedAt) / 1000.0);
    }

    private String csv(String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }

    private String initials(String name) {
        if (name == null || name.isBlank()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private String shortHash(String hash) {
        if (hash == null || hash.length() < 8) return "---";
        return hash.substring(0, 8).toLowerCase(Locale.ROOT) + "...";
    }

    private void start(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("A.L.I.C.E.");
        alert.setHeaderText("Operation failed");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            showError("Could not load " + fxml + ": " + e.getMessage());
        }
    }

    @FXML public void onBack() { nav("admin_dashboard.fxml"); }
    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onInitiateShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onManageUsers() { nav("directory.fxml"); }
    @FXML public void onAddressBook() { nav("directory.fxml"); }
    @FXML public void onSidebarLogout() {
        AuthService.logout();
        nav("login.fxml");
    }

    private record InitialData(
        ApiClient.AdminDashboardResult dashboard,
        List<ApiClient.IntegrityHistoryResult> history
    ) {}

    public record HistoryRow(
        String performedAt,
        String performedBy,
        String blocksChecked,
        String result,
        String notes
    ) {
        static HistoryRow from(ApiClient.IntegrityHistoryResult result) {
            String performedAt = result.performedAt() <= 0 ? "-" : LocalDateTime.ofInstant(
                Instant.ofEpochMilli(result.performedAt()), ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            return new HistoryRow(
                performedAt,
                result.performedByName() == null ? "-" : result.performedByName(),
                String.format("%,d", result.blocksChecked()),
                result.result(),
                result.notes() == null ? "" : result.notes());
        }
    }
}
