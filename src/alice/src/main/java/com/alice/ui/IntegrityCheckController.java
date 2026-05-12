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
import javafx.scene.paint.Color;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class IntegrityCheckController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label statusUserLabel;
    
    @FXML private Label statusIconLabel;
    @FXML private Label statusHeaderLabel;
    @FXML private Label statusSubLabel;

    @FXML private ProgressBar progressBar;
    @FXML private Label progressPercentLabel;
    @FXML private Label startBlockLabel;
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

    @FXML private ComboBox<String> demoCombo;
    @FXML private Button runCheckBtn;

    @FXML private Label statusMessageLabel;
    @FXML private Label statusBlocksLabel;

    private final ApiClient apiClient = new ApiClient();
    private final IntegrityService integrityService = new IntegrityService(apiClient);
    private final AdminDashboardService dashboardService = new AdminDashboardService(apiClient);
    
    private final ObservableList<HistoryRow> historyRows = FXCollections.observableArrayList();
    private int currentBlockHeight = 0;

    @FXML
    public void initialize() {
        User user = AuthService.getCurrentUser();
        if (user != null) {
            userNameLabel.setText(user.getFriendlyName());
            userInitialsLabel.setText(initials(user));
            statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
        }

        setupHistoryTable();
        loadInitialData();
    }

    private void setupHistoryTable() {
        historyTable.setItems(historyRows);
        colPerformedAt.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().performedAt()));
        colPerformedBy.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().performedBy()));
        colBlocksChecked.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().blocksChecked()));
        colResult.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().result()));
        colNotes.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().notes()));

        colResult.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(item);
                badge.getStyleClass().add("badge");
                if ("INTACT".equals(item) || "HEALTHY".equals(item)) {
                    badge.getStyleClass().add("badge-ok");
                } else {
                    badge.getStyleClass().add("badge-bad");
                }
                setGraphic(badge);
            }
        });
    }

    private void loadInitialData() {
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        Task<ApiClient.AdminDashboardResult> task = new Task<>() {
            @Override
            protected ApiClient.AdminDashboardResult call() throws Exception {
                return dashboardService.getDashboard(user.getPublicKey());
            }
        };

        task.setOnSucceeded(e -> {
            ApiClient.AdminDashboardResult res = task.getValue();
            currentBlockHeight = res.blockHeight();
            statusBlocksLabel.setText("Blocks: " + String.format("%,d", currentBlockHeight));
            endBlockLabel.setText("block " + String.format("%,d", currentBlockHeight));
            blocksCheckedLabel.setText("0 / " + String.format("%,d", currentBlockHeight));
            
            chainGroupTitle.setText("HASH CHAIN - TIP REGION (" + (currentBlockHeight - 7) + " - " + currentBlockHeight + ")");
            populateChainTip(res.chainTip());
            
            // Add some mock history
            addMockHistory(user.getFriendlyName());
        });

        new Thread(task).start();
    }

    private void populateChainTip(List<ApiClient.DashboardBlockResult> blocks) {
        chainTipBox.getChildren().clear();
        if (blocks == null) return;
        
        for (ApiClient.DashboardBlockResult b : blocks) {
            VBox card = new VBox(2);
            card.getStyleClass().addAll("chain-node", "chain-node-verified");
            
            Label h = new Label("#" + b.blockHeight());
            h.setStyle("-fx-font-weight: bold;");
            
            Label hash = new Label(shortHash(b.blockHash()));
            hash.getStyleClass().add("mono");
            
            Label v = new Label("v verified");
            v.getStyleClass().add("mono");
            v.setStyle("-fx-font-size: 9px; -fx-text-fill: -alice-good;");
            
            card.getChildren().addAll(h, hash, v);
            chainTipBox.getChildren().add(card);
        }
    }

    private void addMockHistory(String adminName) {
        historyRows.clear();
        historyRows.add(new HistoryRow("2026-05-06 14:23:11", adminName, "1,247", "INTACT", "Manual run, dashboard"));
        historyRows.add(new HistoryRow("2026-05-06 09:14:02", adminName, "1,229", "INTACT", "Scheduled (daily 09:00)"));
        historyRows.add(new HistoryRow("2026-05-05 09:14:00", "Umer Sadan", "1,205", "INTACT", "Scheduled"));
        historyRows.add(new HistoryRow("2026-05-04 16:08:45", adminName, "1,180", "INTACT", "Pre-deployment check"));
    }

    @FXML
    public void onRunCheck() {
        runCheckBtn.setDisable(true);
        statusIconLabel.setText("?");
        statusHeaderLabel.setText("Verifying the ledger...");
        statusSubLabel.setText("Recomputing SHA-256 over every block...");
        
        long startTime = System.currentTimeMillis();
        startTimeLabel.setText(LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss.SS")));
        
        boolean simulateError = "Simulate CORRUPTION".equals(demoCombo.getValue());

        Task<ApiClient.IntegrityCheckResult> task = new Task<>() {
            @Override
            protected ApiClient.IntegrityCheckResult call() throws Exception {
                // Smooth progress animation
                for (int i = 0; i <= 100; i++) {
                    updateProgress(i, 100);
                    long elapsed = System.currentTimeMillis() - startTime;
                    Platform.runLater(() -> elapsedLabel.setText(String.format("%.2fs", elapsed / 1000.0)));
                    Thread.sleep(15); // Quick scan
                }
                
                if (simulateError) {
                    return new ApiClient.IntegrityCheckResult("CORRUPT", currentBlockHeight, currentBlockHeight - 3, "Simulated data tampering detected.", System.currentTimeMillis());
                }
                return integrityService.runIntegrityCheck(AuthService.getCurrentUser().getPublicKey());
            }
        };

        progressBar.progressProperty().bind(task.progressProperty());
        task.progressProperty().addListener((obs, old, val) -> {
            int p = (int)(val.doubleValue() * 100);
            progressPercentLabel.setText(p + "%");
            blocksCheckedLabel.setText(String.format("%,d", (int)(currentBlockHeight * val.doubleValue())) + " / " + String.format("%,d", currentBlockHeight));
        });

        task.setOnSucceeded(e -> {
            ApiClient.IntegrityCheckResult res = task.getValue();
            applyResult(res);
            runCheckBtn.setDisable(false);
            
            // Add to history
            historyRows.add(0, new HistoryRow(
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                AuthService.getCurrentUser().getFriendlyName(),
                String.format("%,d", res.blocksChecked()),
                "HEALTHY".equals(res.result()) ? "INTACT" : "CORRUPT",
                res.notes()
            ));
        });

        new Thread(task).start();
    }

    private void applyResult(ApiClient.IntegrityCheckResult res) {
        if ("HEALTHY".equals(res.result())) {
            statusIconLabel.setText("OK");
            statusIconLabel.setStyle("-fx-text-fill: -alice-good; -fx-font-size: 32px;");
            statusHeaderLabel.setText("Ledger is INTACT.");
            statusSubLabel.setText("All hashes and previous-link pointers verified successfully.");
        } else {
            statusIconLabel.setText("!");
            statusIconLabel.setStyle("-fx-text-fill: -alice-bad; -fx-font-size: 32px;");
            statusHeaderLabel.setText("Ledger CORRUPTION detected!");
            statusSubLabel.setText("Hash mismatch found at block #" + res.mismatchedBlockHeight() + ".");
            
            // Update chain tip cards to show error
            updateChainTipWithError(res.mismatchedBlockHeight());
        }
    }

    private void updateChainTipWithError(int errorHeight) {
        for (javafx.scene.Node n : chainTipBox.getChildren()) {
            if (n instanceof VBox card) {
                Label hLabel = (Label) card.getChildren().get(0);
                int h = Integer.parseInt(hLabel.getText().substring(1));
                if (h >= errorHeight) {
                    card.getStyleClass().remove("chain-node-verified");
                    card.getStyleClass().add("chain-node-error");
                    Label vLabel = (Label) card.getChildren().get(2);
                    vLabel.setText("X CORRUPT");
                    vLabel.setStyle("-fx-text-fill: -alice-bad; -fx-font-size: 9px;");
                }
            }
        }
    }

    private String initials(User user) {
        String name = user.getFriendlyName();
        if (name == null || name.isEmpty()) return "??";
        String[] parts = name.split(" ");
        if (parts.length >= 2) return (parts[0].substring(0,1) + parts[1].substring(0,1)).toUpperCase();        
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
    }

    private String shortHash(String hash) {
        if (hash == null || hash.length() < 8) return "---";
        return hash.substring(0, 4).toLowerCase() + "...";
    }

    private void nav(String fxml) {
        try { App.loadScene(fxml); } catch (Exception e) { e.printStackTrace(); }
    }

    @FXML public void onBack() { nav("admin_dashboard.fxml"); }
    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onInitiateShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onAcceptCustody() { nav("accept_custody.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() { nav("login.fxml"); }
    @FXML public void onManageUsers() { nav("directory.fxml"); }

    public record HistoryRow(String performedAt, String performedBy, String blocksChecked, String result, String notes) {}
}
