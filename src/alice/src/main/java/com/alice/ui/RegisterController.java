package com.alice.ui;

import com.alice.model.User;
import com.alice.service.AuthService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.FileWriter;

public class RegisterController {

    // -- Step 1 ----------------------------------------------------
    @FXML private TextField     usernameField;
    @FXML private TextField     displayNameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private ToggleGroup   roleGroup;
    @FXML private Label         errorLabel;

    // -- Step 2 ----------------------------------------------------
    @FXML private TextArea publicKeyArea;
    @FXML private TextArea privateKeyArea;
    @FXML private Label    fingerprintLabel;

    // -- Step 3 ----------------------------------------------------
    @FXML private TextField filePathField;
    @FXML private CheckBox  savedCheckBox;
    @FXML private Label     step3ErrorLabel;

    // -- Navigation controls ---------------------------------------
    @FXML private Button backBtn;
    @FXML private Button nextBtn;
    @FXML private Button cancelRegistrationBtn;
    @FXML private Label  stepStatusLabel;
    @FXML private Label  stepTitleLabel;
    @FXML private Label  stepSubtitleLabel;

    // -- Stepper sidebar -------------------------------------------
    @FXML private HBox  stepItem1;
    @FXML private HBox  stepItem2;
    @FXML private HBox  stepItem3;
    @FXML private Label stepBadge1;
    @FXML private Label stepBadge2;
    @FXML private Label stepBadge3;

    // -- Step panes ------------------------------------------------
    @FXML private VBox step1Pane;
    @FXML private VBox step2Pane;
    @FXML private VBox step3Pane;

    private int currentStep = 1;
    private boolean accountCreated;
    private String registrationWarning;
    private final AuthService authService = new AuthService();

    @FXML
    private void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
        step3ErrorLabel.setManaged(false);
        step3ErrorLabel.setVisible(false);
    }

    // -- Navigation ------------------------------------------------

    @FXML
    private void onNext() {
        if (currentStep == 1)      doStep1();
        else if (currentStep == 2) goToStep(3);
        else                       doStep3();
    }

    @FXML
    private void onBack() {
        if (currentStep == 3) goToStep(2);
    }

    @FXML
    private void onBackToLogin() {
        if (accountCreated && !savedCheckBox.isSelected()) {
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
            confirmation.setTitle("Leave Registration?");
            confirmation.setHeaderText("Your account was created, but the backup step is incomplete.");
            confirmation.setContentText(registrationWarning == null
                ? "You can still sign in because the encrypted local key was saved, but you "
                    + "should also keep a separate private-key backup. Leave anyway?"
                : "The encrypted local key could not be saved. Leaving now discards the only "
                    + "in-memory copy of the one-time private key. Leave anyway?");
            if (confirmation.showAndWait().filter(ButtonType.OK::equals).isEmpty()) {
                return;
            }
        }
        AuthService.logout();
        try {
            App.loadScene("login.fxml");
        } catch (Exception e) {
            showError("Could not return to sign in: " + e.getMessage());
        }
    }

    // -- Step transitions ------------------------------------------

    private void goToStep(int step) {
        currentStep = step;

        step1Pane.setVisible(step == 1); step1Pane.setManaged(step == 1);
        step2Pane.setVisible(step == 2); step2Pane.setManaged(step == 2);
        step3Pane.setVisible(step == 3); step3Pane.setManaged(step == 3);

        backBtn.setDisable(step != 3);
        nextBtn.setText(step == 3 ? "Complete Registration" : "Next >");
        stepStatusLabel.setText("Step " + step + " of 3");

        switch(step) {
            case 1:
                stepTitleLabel.setText("Account Details");
                stepSubtitleLabel.setText("Please provide the basic information for your new enterprise account.");
                break;
            case 2:
                stepTitleLabel.setText("Generate Wallet");
                stepSubtitleLabel.setText("Your unique cryptographic identity is being created in the ledger.");
                break;
            case 3:
                stepTitleLabel.setText("Security Backup");
                stepSubtitleLabel.setText("Final step: protect your private key to ensure permanent access.");
                break;
        }

        updateStepper();
    }

    private void updateStepper() {
        updateStepItem(stepItem1, stepBadge1, 1);
        updateStepItem(stepItem2, stepBadge2, 2);
        updateStepItem(stepItem3, stepBadge3, 3);
    }

    private void updateStepItem(HBox item, Label badge, int stepNum) {
        item.getStyleClass().remove("step-item-active");
        badge.getStyleClass().removeAll("step-badge-active", "step-badge-done");

        if (stepNum < currentStep) {
            badge.setText("OK");
            badge.getStyleClass().add("step-badge-done");
        } else if (stepNum == currentStep) {
            badge.setText(String.valueOf(stepNum));
            badge.getStyleClass().add("step-badge-active");
            item.getStyleClass().add("step-item-active");
        } else {
            badge.setText(String.valueOf(stepNum));
        }
    }

    // -- Step 1: validate -> register -> populate step 2 ------------

    private void doStep1() {
        String username    = usernameField.getText().trim();
        String displayName = displayNameField.getText().trim();
        String password    = passwordField.getText();
        String confirm     = confirmPasswordField.getText();

        if (username.isEmpty() || displayName.isEmpty() || password.isEmpty()) {
            showError("All fields are required."); return;
        }
        if (!password.equals(confirm)) {
            showError("Passwords do not match."); return;
        }
        if (password.length() < 6) {
            showError("Password must be at least 6 characters."); return;
        }

        RadioButton selected = (RadioButton) roleGroup.getSelectedToggle();
        String role = selected != null ? selected.getText() : "SENDER";

        clearError();
        setRegistrationBusy(true);
        Task<User> task = new Task<>() {
            @Override
            protected User call() throws Exception {
                return authService.register(username, password, displayName, role);
            }
        };
        task.setOnSucceeded(event -> {
            setRegistrationBusy(false);
            User user = task.getValue();
            accountCreated = true;
            registrationWarning = authService.getLastRegistrationWarning();
            populateStep2(user);
            goToStep(2);
            if (registrationWarning != null) {
                Alert warning = new Alert(Alert.AlertType.WARNING);
                warning.setTitle("Account Created - Backup Required");
                warning.setHeaderText("Automatic encrypted key storage failed");
                warning.setContentText(registrationWarning);
                warning.showAndWait();
            }
        });
        task.setOnFailed(event -> {
            setRegistrationBusy(false);
            Throwable error = task.getException();
            if (error instanceof IllegalArgumentException) {
                showError(error.getMessage());
            } else {
                showError("Registration failed: "
                    + (error == null ? "unknown error" : error.getMessage()));
            }
        });
        Thread thread = new Thread(task, "alice-registration");
        thread.setDaemon(true);
        thread.start();
    }

    private void populateStep2(User user) {
        String pubKey  = user.getPublicKey();
        String privKey = AuthService.getCurrentPrivateKey();

        publicKeyArea.setText(pubKey);
        // Show FULL private key - never truncate. User needs to see complete key.
        privateKeyArea.setText(privKey != null ? privKey : "");
        fingerprintLabel.setText(
            "algo:  EC secp256r1  -  fingerprint:  " + computeFingerprint(pubKey)
        );

        String home = System.getProperty("user.home");
        filePathField.setText(home + File.separator + user.getUsername() + "_private_key.key");
    }

    // -- Step 3: browse / save file / confirm ---------------------

    @FXML
    private void onBrowse() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose location to save private key");
        chooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Key Files", "*.key"),
            new FileChooser.ExtensionFilter("All Files", "*.*")
        );
        if (AuthService.getCurrentUser() != null) {
            chooser.setInitialFileName(
                AuthService.getCurrentUser().getUsername() + "_private_key.key"
            );
        }
        File file = chooser.showSaveDialog(App.getStage());
        if (file != null) filePathField.setText(file.getAbsolutePath());
    }

    @FXML
    private void onSaveFile() {
        String path = filePathField.getText().trim();
        if (path.isEmpty()) { showStep3Error("Please choose a location first."); return; }

        try {
            File file = new File(path);
            File parentDir = file.getParentFile();
            if (parentDir != null && !parentDir.exists()) {
                if (!parentDir.mkdirs()) {
                    showStep3Error("Could not create directory: " + parentDir.getAbsolutePath());
                    return;
                }
            }

            String key = AuthService.getCurrentPrivateKey();
            if (key == null || key.isEmpty()) {
                showStep3Error("Private key not available. Please restart registration.");
                return;
            }

            try (FileWriter fw = new FileWriter(file)) {
                fw.write("A.L.I.C.E Private Key\n");
                fw.write("Username: " + AuthService.getCurrentUser().getUsername() + "\n");
                fw.write("Generated: " + java.time.LocalDateTime.now() + "\n");
                fw.write("KEEP THIS FILE SECURE. DO NOT SHARE.\n\n");
                fw.write(key);
                fw.write("\n");
            }

            // Verify file was written
            if (file.exists() && file.length() > 0) {
                savedCheckBox.setSelected(true);
                clearStep3Error();
                // Show success feedback on the button itself via alert
                Alert success = new Alert(Alert.AlertType.INFORMATION);
                success.setTitle("Key Saved");
                success.setHeaderText(null);
                success.setContentText("Private key saved to:\n" + file.getAbsolutePath() + "\n\n(" + file.length() + " bytes)");
                success.showAndWait();
            } else {
                showStep3Error("File was not created. Check permissions.");
            }
        } catch (Exception e) {
            showStep3Error("Could not save file: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void doStep3() {
        if (!savedCheckBox.isSelected()) {
            showStep3Error("Please save your private key and confirm before continuing.");
            return;
        }
        AuthService.logout();
        try { App.loadScene("login.fxml"); } catch (Exception e) {
            showStep3Error("Could not navigate to login.");
        }
    }

    private void setRegistrationBusy(boolean busy) {
        nextBtn.setDisable(busy);
        backBtn.setDisable(busy || currentStep != 3);
        cancelRegistrationBtn.setDisable(busy);
        usernameField.setDisable(busy);
        displayNameField.setDisable(busy);
        passwordField.setDisable(busy);
        confirmPasswordField.setDisable(busy);
        stepStatusLabel.setText(busy ? "Creating account..." : "Step " + currentStep + " of 3");
    }

    // -- Helpers ---------------------------------------------------

    private String computeFingerprint(String pubKey) {
        int start = pubKey.startsWith("04") ? 2 : 0;
        int end   = Math.min(start + 12, pubKey.length());
        String hex = pubKey.substring(start, end);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 1 < hex.length(); i += 2) {
            if (sb.length() > 0) sb.append(":");
            sb.append(hex, i, i + 2);
        }
        return sb.toString();
    }

    private void showError(String msg) {
        errorLabel.setText(msg);
        errorLabel.setManaged(true);
        errorLabel.setVisible(true);
    }

    private void clearError() {
        errorLabel.setText("");
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
    }

    private void showStep3Error(String msg) {
        step3ErrorLabel.setText(msg);
        step3ErrorLabel.setManaged(true);
        step3ErrorLabel.setVisible(true);
    }

    private void clearStep3Error() {
        step3ErrorLabel.setText("");
        step3ErrorLabel.setManaged(false);
        step3ErrorLabel.setVisible(false);
    }
}
