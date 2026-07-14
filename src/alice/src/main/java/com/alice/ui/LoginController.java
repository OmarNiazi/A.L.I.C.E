package com.alice.ui;

import com.alice.model.User;
import com.alice.service.AuthService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.util.prefs.Preferences;

public class LoginController {

    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label         errorLabel;
    @FXML private CheckBox      rememberCheck;
    @FXML private Label         statusLabel;
    @FXML private Button        signInButton;

    private final AuthService authService = new AuthService();
    private final Preferences preferences = Preferences.userNodeForPackage(LoginController.class);

    private static final String REMEMBERED_USERNAME = "rememberedUsername";

    @FXML
    private void initialize() {
        errorLabel.setManaged(false);
        errorLabel.setVisible(false);
        String rememberedUsername = preferences.get(REMEMBERED_USERNAME, "");
        usernameField.setText(rememberedUsername);
        rememberCheck.setSelected(!rememberedUsername.isBlank());
        Platform.runLater(() -> {
            if (rememberedUsername.isBlank()) {
                usernameField.requestFocus();
            } else {
                passwordField.requestFocus();
            }
        });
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

        setBusy(true);
        Task<User> task = new Task<>() {
            @Override
            protected User call() throws Exception {
                return authService.login(username, password);
            }
        };
        task.setOnSucceeded(event -> {
            setBusy(false);
            User user = task.getValue();
            if (user == null) {
                showError("Invalid username or password.");
                return;
            }
            rememberUsername(username);
            try {
                navigateToDashboard(user);
            } catch (Exception e) {
                showError("Could not open the dashboard: " + e.getMessage());
            }
        });
        task.setOnFailed(event -> {
            setBusy(false);
            Throwable error = task.getException();
            showError("Connection error: " + (error == null ? "unknown error" : error.getMessage()));
        });
        Thread thread = new Thread(task, "alice-login");
        thread.setDaemon(true);
        thread.start();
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

    private void setBusy(boolean busy) {
        signInButton.setDisable(busy);
        usernameField.setDisable(busy);
        passwordField.setDisable(busy);
        rememberCheck.setDisable(busy);
        statusLabel.setText(busy
            ? "Connecting to alice-api / Azure SQL..."
            : "Connected: alice-api / Azure SQL");
    }

    private void rememberUsername(String username) {
        if (rememberCheck.isSelected()) {
            preferences.put(REMEMBERED_USERNAME, username);
        } else {
            preferences.remove(REMEMBERED_USERNAME);
        }
    }
}













