package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.CustodyService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class CustodyController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label userRoleLabel;
    @FXML private Label statusWalletLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;
    @FXML private Label statusMessageLabel;
    @FXML private HBox initiateShipmentItem;
    @FXML private HBox myShipmentsItem;

    @FXML private TextField assetIdField;
    @FXML private Button lookupButton;
    @FXML private ProgressIndicator progressIndicator;
    @FXML private Label errorLabel;
    @FXML private Label currentHolderLabel;
    @FXML private Label currentStatusLabel;
    @FXML private VBox assetDetailsBox;
    @FXML private Button acceptButton;

    @FXML private Label previewAssetIdLabel;
    @FXML private Label previewFromPkLabel;
    @FXML private Label previewToPkLabel;

    private final ApiClient apiClient = new ApiClient();
    private final CustodyService custodyService = new CustodyService(apiClient);

    private ApiClient.CustodyContextResult custodyContext;
    private boolean transferAllowed;
    private Task<?> activeTask;

    @FXML
    public void initialize() {
        hide(assetDetailsBox);
        hide(errorLabel);
        hide(progressIndicator);

        User user = AuthService.getCurrentUser();
        if (user == null) {
            Platform.runLater(() -> nav("login.fxml"));
            return;
        }

        userNameLabel.setText(user.getFriendlyName());
        userInitialsLabel.setText(initials(user.getFriendlyName()));
        userRoleLabel.setText(user.getRole().name());
        statusWalletLabel.setText(truncatePk(user.getPublicKey()));
        statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
        previewToPkLabel.setText(truncatePk(user.getPublicKey()));
        setVisible(initiateShipmentItem, user.getRole() == User.Role.ADMIN);
        setVisible(myShipmentsItem, user.getRole() == User.Role.ADMIN);
        updateClock();

        assetIdField.textProperty().addListener((observable, oldValue, value) -> {
            if (custodyContext != null && !custodyContext.assetId().equals(value.trim())) {
                custodyContext = null;
                transferAllowed = false;
                hide(assetDetailsBox);
            }
        });
        if (user.getRole() != User.Role.COURIER && user.getRole() != User.Role.ADMIN) {
            showError("Accept Custody is available only to COURIER and ADMIN accounts.");
            lookupButton.setDisable(true);
        }
    }

    public void setAssetId(String assetId) {
        assetIdField.setText(assetId == null ? "" : assetId.trim());
        if (!assetIdField.getText().isBlank()) {
            Platform.runLater(this::onLookupAsset);
        }
    }

    @FXML
    public void onLookupAsset() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }
        String assetId = assetIdField.getText().trim();
        if (assetId.isEmpty()) {
            showError("Please enter an Asset ID.");
            return;
        }

        clearError();
        setRunning(true, "Loading custody context...");
        Task<ApiClient.CustodyContextResult> task = new Task<>() {
            @Override
            protected ApiClient.CustodyContextResult call() throws Exception {
                return custodyService.getCustodyContext(assetId, user.getPublicKey());
            }
        };
        activeTask = task;
        task.setOnSucceeded(event -> {
            if (activeTask != task) return;
            if (task.getValue() == null) {
                custodyContext = null;
                transferAllowed = false;
                setRunning(false, "Asset not found");
                hide(assetDetailsBox);
                showError("No shipment exists with Asset ID " + assetId + ".");
                return;
            }
            setRunning(false, "Asset ready for custody transfer");
            applyContext(task.getValue());
        });
        task.setOnFailed(event -> {
            if (activeTask != task) return;
            custodyContext = null;
            transferAllowed = false;
            setRunning(false, "Lookup failed");
            hide(assetDetailsBox);
            Throwable error = task.getException();
            showError("Could not load custody context: "
                + (error == null ? "unknown error" : error.getMessage()));
        });
        start(task, "alice-custody-lookup");
    }

    private void applyContext(ApiClient.CustodyContextResult context) {
        custodyContext = context;
        User user = AuthService.getCurrentUser();
        transferAllowed = user != null
            && !user.getPublicKey().equals(context.currentHolderPK());
        currentHolderLabel.setText(context.holderName() + " ("
            + truncatePk(context.currentHolderPK()) + ")");
        currentStatusLabel.setText(context.currentStatus());
        currentStatusLabel.getStyleClass().removeAll(
            "badge-info", "badge-warn", "badge-bad", "badge-neutral");
        currentStatusLabel.getStyleClass().add("CREATED".equals(context.currentStatus())
            ? "badge-neutral" : "badge-info");
        previewAssetIdLabel.setText(context.assetId());
        previewFromPkLabel.setText(truncatePk(context.currentHolderPK()));
        show(assetDetailsBox);
        acceptButton.setDisable(!transferAllowed);
        if (!transferAllowed) {
            showError("This wallet already holds the asset; a self-to-self custody transfer is not valid.");
            statusMessageLabel.setText("Already the current holder");
        }
    }

    @FXML
    public void onAcceptCustody() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }
        if (custodyContext == null || !transferAllowed) {
            showError("Look up an eligible asset before accepting custody.");
            return;
        }

        String privateKey = AuthService.getCurrentPrivateKey();
        if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
            privateKey = promptForPrivateKey();
        }
        if (privateKey == null || privateKey.isBlank()) return;
        if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
            showError("The private key does not match the signed-in user's public key.");
            return;
        }
        AuthService.setSessionPrivateKey(privateKey.trim());

        String assetId = custodyContext.assetId();
        String fromPublicKey = custodyContext.currentHolderPK();
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Accept Custody");
        confirmation.setHeaderText("Sign CUSTODY_TRANSFER for " + assetId + "?");
        confirmation.setContentText("Custody will move from " + custodyContext.holderName()
            + " to " + user.getFriendlyName() + ". This ledger entry is permanent.");
        if (confirmation.showAndWait().filter(ButtonType.OK::equals).isEmpty()) return;

        submitTransfer(assetId, fromPublicKey, user.getPublicKey(), privateKey);
    }

    private void submitTransfer(String assetId, String fromPublicKey, String courierPublicKey,
                                String privateKey) {
        clearError();
        setRunning(true, "Signing and submitting custody transfer...");
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return custodyService.acceptCustody(
                    assetId, fromPublicKey, courierPublicKey, privateKey);
            }
        };
        activeTask = task;
        task.setOnSucceeded(event -> {
            if (activeTask != task) return;
            setRunning(false, "Custody accepted");
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Custody Accepted");
            alert.setHeaderText("CUSTODY_TRANSFER recorded successfully");
            alert.setContentText("Transaction hash: " + task.getValue());
            alert.showAndWait();
            onBack();
        });
        task.setOnFailed(event -> {
            if (activeTask != task) return;
            setRunning(false, "Transfer failed");
            Throwable error = task.getException();
            showError("Could not accept custody: "
                + (error == null ? "unknown error" : error.getMessage()));
        });
        start(task, "alice-custody-submit");
    }

    private String promptForPrivateKey() {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Private Key Required");
        dialog.setHeaderText("Sign the CUSTODY_TRANSFER transaction");
        ButtonType continueButton = new ButtonType("Use Key", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(continueButton, ButtonType.CANCEL);
        PasswordField keyField = new PasswordField();
        keyField.setPromptText("Private key hex");
        keyField.setPrefWidth(520);
        VBox content = new VBox(10,
            new Label("The private key is used locally and is never sent to the API."),
            keyField);
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> {
            if (button != continueButton) return null;
            String key = keyField.getText().trim();
            return key.isEmpty() ? null : key;
        });
        return dialog.showAndWait().orElse(null);
    }

    private void setRunning(boolean running, String message) {
        lookupButton.setDisable(running);
        acceptButton.setDisable(running || !transferAllowed);
        assetIdField.setDisable(running);
        progressIndicator.setManaged(running);
        progressIndicator.setVisible(running);
        statusMessageLabel.setText(message);
        updateClock();
    }

    private void updateClock() {
        dateTimeLabel.setText(LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")));
    }

    private void start(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private void showError(String message) {
        errorLabel.setText(message);
        show(errorLabel);
    }

    private void clearError() {
        errorLabel.setText("");
        hide(errorLabel);
    }

    private void show(Node node) {
        node.setManaged(true);
        node.setVisible(true);
    }

    private void hide(Node node) {
        node.setManaged(false);
        node.setVisible(false);
    }

    private void setVisible(Node node, boolean visible) {
        node.setManaged(visible);
        node.setVisible(visible);
    }

    private String initials(String name) {
        if (name == null || name.isBlank()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                .toUpperCase(Locale.ROOT);
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private String truncatePk(String publicKey) {
        if (publicKey == null || publicKey.length() < 18) return publicKey == null ? "-" : publicKey;
        return publicKey.substring(0, 8) + "..." + publicKey.substring(publicKey.length() - 8);
    }

    private void nav(String fxml) {
        try {
            App.loadScene(fxml);
        } catch (Exception e) {
            showError("Could not load " + fxml + ": " + e.getMessage());
        }
    }

    @FXML public void onBack() {
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }
        switch (user.getRole()) {
            case ADMIN -> nav("admin_dashboard.fxml");
            case COURIER -> nav("courier_dashboard.fxml");
            case SENDER -> nav("sender_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
        }
    }

    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onInitiateShipment() { nav("initiate_shipment.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onAddressBook() { nav("directory.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() {
        if (activeTask != null) activeTask.cancel(true);
        AuthService.logout();
        nav("login.fxml");
    }
}
