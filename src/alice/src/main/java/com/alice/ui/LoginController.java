package com.alice.ui;

import com.alice.model.User;
import com.alice.service.AuthService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

public class LoginController {

    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label         errorLabel;
    @FXML private CheckBox      rememberCheck;
    @FXML private Label         statusLabel;

    private final AuthService authService = new AuthService();

    @FXML
    private void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
        Platform.runLater(() -> usernameField.requestFocus());
    }

    @FXML
    private void onLogin() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        clearError();

        if (username.isEmpty() || password.isEmpty()) {
            showError("Please enter username and password.");
            return;
        }

        try {
            User user = authService.login(username, password);
            if (user == null) {
                showError("Invalid username or password.");
                return;
            }
            System.out.println("Login success: User=" + user.getUsername() + ", Role=" + user.getRole());
            navigateToDashboard(user);
        } catch (Exception e) {
            showError("Connection error: " + e.getMessage());
        }
    }

    @FXML
    private void onRegister() {
        try {
            App.loadScene("register.fxml");
        } catch (Exception e) {
            showError("Could not open registration.");
        }
    }

    @FXML
    private void onCancel() {
        Platform.exit();
    }

    private void navigateToDashboard(User user) throws Exception {
        switch (user.getRole()) {
            case ADMIN    -> App.loadScene("admin_dashboard.fxml");
            case SENDER   -> App.loadScene("sender_dashboard.fxml");
            case COURIER  -> App.loadScene("courier_dashboard.fxml");
            case RECEIVER -> App.loadScene("receiver_dashboard.fxml");
        }
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setManaged(true);
        errorLabel.setVisible(true);
    }

    private void clearError() {
        errorLabel.setText("");
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
    }
}














