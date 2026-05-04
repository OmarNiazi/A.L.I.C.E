package com.alice.ui;

import com.alice.service.AuthService;
import javafx.fxml.FXML;
import javafx.scene.control.Label;

public class DashboardController {

    @FXML private Label welcomeLabel;

    @FXML
    private void initialize() {
        if (AuthService.getCurrentUser() != null) {
            welcomeLabel.setText("Welcome, " + AuthService.getCurrentUser().getFriendlyName());
        }
    }

    @FXML
    private void onLogout() {
        AuthService.logout();
        try {
            App.loadScene("login.fxml");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
