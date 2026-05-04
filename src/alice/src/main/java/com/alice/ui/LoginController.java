package com.alice.ui;

import com.alice.model.User;
import com.alice.service.AuthService;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

public class LoginController {

    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label         errorLabel;

    private final AuthService authService = new AuthService();

    @FXML
    private void onLogin() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        errorLabel.setText("");

        if (username.isEmpty() || password.isEmpty()) {
            errorLabel.setText("Please enter username and password.");
            return;
        }

        try {
            User user = authService.login(username, password);
            if (user == null) {
                errorLabel.setText("Invalid username or password.");
                return;
            }
            navigateToDashboard(user);
        } catch (Exception e) {
            errorLabel.setText("Connection error: " + e.getMessage());
        }
    }

    @FXML
    private void onRegister() {
        try {
            App.loadScene("register.fxml");
        } catch (Exception e) {
            errorLabel.setText("Could not open registration.");
        }
    }

    private void navigateToDashboard(User user) throws Exception {
        switch (user.getRole()) {
            case ADMIN    -> App.loadScene("admin_dashboard.fxml");
            case SENDER   -> App.loadScene("sender_dashboard.fxml");
            case COURIER  -> App.loadScene("courier_dashboard.fxml");
            case RECEIVER -> App.loadScene("receiver_dashboard.fxml");
        }
    }
}
