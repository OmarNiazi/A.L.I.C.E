package com.alice.ui;

import com.alice.api.ApiClient;
import com.alice.blockchain.CryptoUtil;
import com.alice.model.User;
import com.alice.service.AuthService;
import com.alice.service.ShipmentService;
import com.alice.service.UserManagementService;
import com.google.gson.Gson;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Callback;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ShipmentController {

    @FXML private Label userNameLabel;
    @FXML private Label userInitialsLabel;
    @FXML private Label userRoleLabel;
    @FXML private Label statusWalletLabel;
    @FXML private Label statusUserLabel;
    @FXML private Label dateTimeLabel;
    @FXML private Label operationStatusLabel;

    @FXML private TextField receiverPkField;
    @FXML private HBox recentReceiversBox;
    @FXML private TextField descriptionField;
    @FXML private TextField referenceField;
    @FXML private TextField weightField;
    @FXML private TextField dimensionsField;
    @FXML private ComboBox<String> fragilityCombo;
    @FXML private TextField valueField;
    @FXML private TextArea notesArea;
    @FXML private Button submitButton;
    @FXML private Label errorLabel;

    @FXML private Label previewAssetIdLabel;
    @FXML private Label previewSenderPkLabel;
    @FXML private Label previewReceiverPkLabel;

    private final ApiClient apiClient = new ApiClient();
    private final ShipmentService shipmentService = new ShipmentService(apiClient);
    private final UserManagementService userManagementService = new UserManagementService(apiClient);
    private final Gson gson = new Gson();

    private List<ApiClient.ManagedUserResult> receivers = List.of();
    private boolean directoryLoading;
    private boolean openPickerWhenLoaded;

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
        userInitialsLabel.setText(initials(user.getFriendlyName()));
        userRoleLabel.setText(user.getRole().name());
        statusWalletLabel.setText(truncatePk(user.getPublicKey()));
        statusUserLabel.setText(user.getFriendlyName() + " - " + user.getRole());
        previewSenderPkLabel.setText(truncatePk(user.getPublicKey()));

        fragilityCombo.getItems().setAll("STANDARD", "FRAGILE", "HIGHLY FRAGILE", "SENSITIVE");
        fragilityCombo.setValue("STANDARD");

        receiverPkField.textProperty().addListener((observable, oldValue, value) -> {
            boolean missing = value == null || value.isBlank();
            previewReceiverPkLabel.setText(missing ? "- required -" : truncatePk(value.trim()));
            previewReceiverPkLabel.setStyle(missing
                ? "-fx-text-fill: -alice-bad;"
                : "-fx-text-fill: -alice-ink;");
        });

        Platform.runLater(() -> {
            dateTimeLabel.setText(LocalDateTime.now().format(
                DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")));
            descriptionField.requestFocus();
        });
        loadReceivers(false);
    }

    @FXML
    public void onSignAndInitiate() {
        clearError();
        User user = AuthService.getCurrentUser();
        if (user == null) {
            nav("login.fxml");
            return;
        }

        String receiverPk = receiverPkField.getText().trim();
        String description = descriptionField.getText().trim();
        if (receiverPk.isEmpty()) {
            showError("Please select or paste a receiver public key.");
            return;
        }
        if (description.isEmpty()) {
            showError("Please provide a brief asset description.");
            return;
        }
        if (receiverPk.equals(user.getPublicKey())) {
            showError("The sender and receiver must be different users.");
            return;
        }
        try {
            CryptoUtil.hexToPublicKey(receiverPk);
        } catch (RuntimeException e) {
            showError("Receiver public key is not a valid secp256r1 key.");
            return;
        }

        String privateKey = AuthService.getCurrentPrivateKey();
        if (privateKey == null || privateKey.isBlank()) {
            privateKey = promptForPrivateKey();
        }
        if (privateKey == null || privateKey.isBlank()) {
            return;
        }
        if (!AuthService.privateKeyMatchesCurrentUser(privateKey)) {
            showError("The private key does not match the signed-in user's public key.");
            return;
        }
        AuthService.setSessionPrivateKey(privateKey.trim());

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("description", description);
        metadata.put("reference", referenceField.getText().trim());
        metadata.put("weight", weightField.getText().trim());
        metadata.put("dimensions", dimensionsField.getText().trim());
        metadata.put("fragility", fragilityCombo.getValue());
        metadata.put("value", valueField.getText().trim());
        metadata.put("notes", notesArea.getText().trim());
        submitShipment(user, receiverPk, gson.toJson(metadata), privateKey);
    }

    private void submitShipment(User user, String receiverPk, String metadataJson,
                                String privateKey) {
        setSubmitting(true);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return shipmentService.initiateShipment(user, receiverPk, metadataJson, privateKey);
            }
        };
        task.setOnSucceeded(event -> {
            setSubmitting(false);
            String assetId = task.getValue();
            previewAssetIdLabel.setText(assetId);
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Shipment Initiated");
            alert.setHeaderText("Ledger entry created successfully");
            alert.setContentText("Asset ID: " + assetId
                + "\n\nThe shipment is awaiting courier pickup.");
            alert.showAndWait();
            onBack();
        });
        task.setOnFailed(event -> {
            setSubmitting(false);
            Throwable error = task.getException();
            showError("Failed to initiate shipment: "
                + (error == null ? "unknown error" : error.getMessage()));
        });
        Thread thread = new Thread(task, "alice-initiate-shipment");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    public void onFindReceiver() {
        if (receivers.isEmpty()) {
            loadReceivers(true);
        } else {
            showReceiverPicker();
        }
    }

    @FXML
    public void onAddressBook() {
        onFindReceiver();
    }

    @FXML
    public void onPastePk() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (clipboard.hasString()) {
            receiverPkField.setText(clipboard.getString().trim());
        }
    }

    public void setReceiverPublicKey(String publicKey) {
        receiverPkField.setText(publicKey == null ? "" : publicKey.trim());
    }

    private void loadReceivers(boolean openPicker) {
        if (directoryLoading) {
            openPickerWhenLoaded |= openPicker;
            return;
        }
        User user = AuthService.getCurrentUser();
        if (user == null) return;

        directoryLoading = true;
        openPickerWhenLoaded = openPicker;
        operationStatusLabel.setText("Loading receiver directory...");
        Task<List<ApiClient.ManagedUserResult>> task = new Task<>() {
            @Override
            protected List<ApiClient.ManagedUserResult> call() throws Exception {
                return userManagementService.listUsers(user.getPublicKey()).stream()
                    .filter(candidate -> "RECEIVER".equals(candidate.role())
                        || "ADMIN".equals(candidate.role()))
                    .filter(candidate -> "ACTIVE".equals(candidate.accountStatus()))
                    .toList();
            }
        };
        task.setOnSucceeded(event -> {
            directoryLoading = false;
            receivers = task.getValue();
            populateRecentReceivers();
            operationStatusLabel.setText("Ready to sign");
            if (openPickerWhenLoaded) showReceiverPicker();
            openPickerWhenLoaded = false;
        });
        task.setOnFailed(event -> {
            directoryLoading = false;
            recentReceiversBox.getChildren().setAll(new Label("Directory unavailable"));
            operationStatusLabel.setText("Receiver directory unavailable");
            if (openPickerWhenLoaded) {
                Throwable error = task.getException();
                showError("Could not load receivers: "
                    + (error == null ? "unknown error" : error.getMessage()));
            }
            openPickerWhenLoaded = false;
        });
        Thread thread = new Thread(task, "alice-load-receivers");
        thread.setDaemon(true);
        thread.start();
    }

    private void populateRecentReceivers() {
        recentReceiversBox.getChildren().clear();
        Label caption = new Label("Recent receivers:");
        caption.getStyleClass().add("brand-subtitle");
        recentReceiversBox.getChildren().add(caption);
        if (receivers.isEmpty()) {
            recentReceiversBox.getChildren().add(
                new Label("No active receiver or administrator accounts found"));
            return;
        }
        receivers.stream().limit(3).forEach(receiver -> {
            Button button = new Button(receiver.friendlyName());
            button.getStyleClass().add("btn-small");
            button.setOnAction(event -> setReceiverPublicKey(receiver.publicKey()));
            recentReceiversBox.getChildren().add(button);
        });
    }

    private void showReceiverPicker() {
        if (receivers.isEmpty()) {
            showError("No active receiver or administrator accounts are available.");
            return;
        }

        Dialog<ApiClient.ManagedUserResult> dialog = new Dialog<>();
        dialog.setTitle("Find Receiver");
        dialog.setHeaderText("Select an active receiver or administrator account");
        ButtonType selectType = new ButtonType("Select Receiver", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(selectType, ButtonType.CANCEL);

        TextField search = new TextField();
        search.setPromptText("Search name, username, or public key");
        FilteredList<ApiClient.ManagedUserResult> filtered = new FilteredList<>(
            FXCollections.observableArrayList(receivers), user -> true);
        ListView<ApiClient.ManagedUserResult> list = new ListView<>(filtered);
        list.setPrefSize(600, 320);
        Callback<ListView<ApiClient.ManagedUserResult>, ListCell<ApiClient.ManagedUserResult>> cells =
            ignored -> new ListCell<>() {
                @Override
                protected void updateItem(ApiClient.ManagedUserResult user, boolean empty) {
                    super.updateItem(user, empty);
                    setText(empty || user == null ? null
                        : user.friendlyName() + "  (@" + user.username() + ")  "
                            + truncatePk(user.publicKey()));
                }
            };
        list.setCellFactory(cells);
        search.textProperty().addListener((observable, oldValue, value) -> {
            String query = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(candidate -> query.isEmpty()
                || safeLower(candidate.friendlyName()).contains(query)
                || safeLower(candidate.username()).contains(query)
                || safeLower(candidate.publicKey()).contains(query));
        });

        VBox content = new VBox(10, search, list);
        dialog.getDialogPane().setContent(content);
        Node selectButton = dialog.getDialogPane().lookupButton(selectType);
        selectButton.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        dialog.setResultConverter(button -> button == selectType
            ? list.getSelectionModel().getSelectedItem()
            : null);
        list.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && list.getSelectionModel().getSelectedItem() != null) {
                selectButton.fireEvent(new javafx.event.ActionEvent());
            }
        });
        dialog.showAndWait().ifPresent(receiver -> setReceiverPublicKey(receiver.publicKey()));
    }

    private String promptForPrivateKey() {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Private Key Required");
        dialog.setHeaderText("Sign the GENESIS transaction");
        ButtonType signType = new ButtonType("Use Key", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(signType, ButtonType.CANCEL);
        TextArea keyArea = new TextArea();
        keyArea.setPromptText("Paste your private key hex");
        keyArea.setPrefRowCount(4);
        keyArea.setWrapText(true);
        dialog.getDialogPane().setContent(new VBox(10,
            new Label("The private key stays on this device and is never sent to the API."),
            keyArea));
        dialog.setResultConverter(button -> {
            if (button != signType) return null;
            String key = keyArea.getText().trim();
            return key.isEmpty() ? null : key;
        });
        return dialog.showAndWait().orElse(null);
    }

    private void setSubmitting(boolean submitting) {
        submitButton.setDisable(submitting);
        operationStatusLabel.setText(submitting
            ? "Signing and submitting shipment..."
            : "Ready to sign");
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setManaged(true);
        errorLabel.setVisible(true);
        operationStatusLabel.setText("Action required");
    }

    private void clearError() {
        errorLabel.setText("");
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
    }

    private String initials(String name) {
        if (name == null || name.isBlank()) return "??";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    private String truncatePk(String publicKey) {
        if (publicKey == null || publicKey.length() < 16) return publicKey == null ? "-" : publicKey;
        return publicKey.substring(0, 8) + "..." + publicKey.substring(publicKey.length() - 8);
    }

    private String safeLower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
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
            case SENDER -> nav("sender_dashboard.fxml");
            case COURIER -> nav("courier_dashboard.fxml");
            case RECEIVER -> nav("receiver_dashboard.fxml");
        }
    }

    @FXML public void onDashboard() { onBack(); }
    @FXML public void onDirectory() { nav("directory.fxml"); }
    @FXML public void onMyShipments() { nav("my_shipments.fxml"); }
    @FXML public void onTrackAsset() { nav("track_asset.fxml"); }
    @FXML public void onAuditTrail() { nav("audit_trail.fxml"); }
    @FXML public void onProfile() { nav("profile.fxml"); }
    @FXML public void onSidebarLogout() {
        AuthService.logout();
        nav("login.fxml");
    }
}
