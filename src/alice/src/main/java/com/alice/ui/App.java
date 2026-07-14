package com.alice.ui;

import com.alice.api.BearerTokenStore;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    private static Stage primaryStage;
    private final Runnable sessionExpiredHandler = this::showLoginAfterSessionExpiry;

    @Override
    public void start(Stage stage) throws Exception {
        primaryStage = stage;
        BearerTokenStore.addSessionExpiredListener(sessionExpiredHandler);
        stage.setTitle("A.L.I.C.E. - Sign In");
        stage.setResizable(true);
        stage.setMinWidth(460);
        stage.setMinHeight(560);
        loadScene("login.fxml");
        stage.show();
    }

    @Override
    public void stop() {
        BearerTokenStore.removeSessionExpiredListener(sessionExpiredHandler);
    }

    private void showLoginAfterSessionExpiry() {
        Platform.runLater(() -> {
            if (primaryStage == null) return;
            try {
                loadScene("login.fxml");
            } catch (Exception error) {
                System.err.println("Could not return to the login screen: " + error.getMessage());
            }
        });
    }

    /**
     * Loads a screen into the primary stage and returns its controller.  Returning
     * the controller lets callers hand context (for example, a selected asset ID)
     * to the new screen without introducing global UI state.
     */
    public static <T> T loadScene(String fxml) throws Exception {
        java.net.URL res = App.class.getResource("/fxml/" + fxml);
        if (res == null) {
            throw new java.io.FileNotFoundException("Could not find FXML file: /fxml/" + fxml);
        }
        FXMLLoader loader = new FXMLLoader(res);
        Parent root = loader.load();
        Scene scene = new Scene(root);
        java.net.URL css = App.class.getResource("/css/styles.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        primaryStage.setScene(scene);
        primaryStage.setTitle(titleFor(fxml));
        if ("login.fxml".equals(fxml)) {
            primaryStage.setMinWidth(460);
            primaryStage.setMinHeight(560);
        } else {
            primaryStage.setMinWidth(900);
            primaryStage.setMinHeight(600);
        }
        primaryStage.sizeToScene();
        primaryStage.centerOnScreen();
        return loader.getController();
    }

    private static String titleFor(String fxml) {
        return switch (fxml) {
            case "login.fxml" -> "A.L.I.C.E. - Sign In";
            case "register.fxml" -> "A.L.I.C.E. - Register";
            case "wallet_generation.fxml" -> "A.L.I.C.E. - Wallet";
            case "admin_dashboard.fxml" -> "A.L.I.C.E. - Administrator Console";
            case "sender_dashboard.fxml" -> "A.L.I.C.E. - Sender Workspace";
            case "courier_dashboard.fxml" -> "A.L.I.C.E. - Courier Workspace";
            case "receiver_dashboard.fxml" -> "A.L.I.C.E. - Receiver Workspace";
            case "initiate_shipment.fxml" -> "A.L.I.C.E. - Initiate Shipment";
            case "accept_custody.fxml" -> "A.L.I.C.E. - Accept Custody";
            case "confirm_delivery.fxml" -> "A.L.I.C.E. - Confirm Delivery";
            case "report_damage.fxml" -> "A.L.I.C.E. - Report Damage";
            case "integrity_check.fxml" -> "A.L.I.C.E. - Integrity Check";
            case "track_asset.fxml" -> "A.L.I.C.E. - Track Asset";
            case "audit_trail.fxml" -> "A.L.I.C.E. - Audit Trail";
            case "my_shipments.fxml" -> "A.L.I.C.E. - My Shipments";
            case "directory.fxml" -> "A.L.I.C.E. - Directory";
            case "profile.fxml" -> "A.L.I.C.E. - Profile";
            default -> "A.L.I.C.E.";
        };
    }

    public static Stage getStage() { return primaryStage; }

    public static void main(String[] args) { launch(args); }
}
