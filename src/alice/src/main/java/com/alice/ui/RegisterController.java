package com.alice.ui;

import com.alice.model.User;
import com.alice.service.AuthService;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.FileWriter;

public class RegisterController {

    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private TextField     friendlyNameField;
    @FXML private ComboBox<String> roleComboBox;
    @FXML private Label         errorLabel;
    @FXML private Label         successLabel;

    private final AuthService authService = new AuthService();

    @FXML
    private void initialize() {
        roleComboBox.getItems().addAll("SENDER", "COURIER", "RECEIVER");
        roleComboBox.setValue("SENDER");
    }

    @FXML
    private void onRegister() {
        errorLabel.setText("");
        successLabel.setText("");

        String username    = usernameField.getText().trim();
        String password    = passwordField.getText();
        String confirm     = confirmPasswordField.getText();
        String name        = friendlyNameField.getText().trim();
        String role        = roleComboBox.getValue();

        if (username.isEmpty() || password.isEmpty() || name.isEmpty()) {
            errorLabel.setText("All fields are required.");
            return;
        }
        if (!password.equals(confirm)) {
            errorLabel.setText("Passwords do not match.");
            return;
        }
        if (password.length() < 6) {
            errorLabel.setText("Password must be at least 6 characters.");
            return;
        }

        try {
            User user = authService.register(username, password, name, role);
            promptSavePrivateKey(user.getUsername());
        } catch (IllegalArgumentException e) {
            errorLabel.setText(e.getMessage());
        } catch (Exception e) {
            errorLabel.setText("Registration failed: " + e.getMessage());
        }
    }

    private void promptSavePrivateKey(String username) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Your Private Key — Keep this file safe!");
        chooser.setInitialFileName(username + "_private_key.txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text Files", "*.txt"));
        File file = chooser.showSaveDialog(App.getStage());

        if (file != null) {
            try (FileWriter fw = new FileWriter(file)) {
                fw.write("A.L.I.C.E Private Key\n");
                fw.write("Username: " + username + "\n");
                fw.write("KEEP THIS FILE SECURE. DO NOT SHARE.\n\n");
                fw.write(AuthService.getCurrentPrivateKey());
                successLabel.setText("Registered! Private key saved. You can now log in.");
            } catch (Exception e) {
                errorLabel.setText("Could not save private key file.");
            }
        } else {
            successLabel.setText("Registered! WARNING: Private key not saved.");
        }
    }

    @FXML
    private void onBackToLogin() {
        try {
            App.loadScene("login.fxml");
        } catch (Exception e) {
            errorLabel.setText("Could not return to login.");
        }
    }
}
