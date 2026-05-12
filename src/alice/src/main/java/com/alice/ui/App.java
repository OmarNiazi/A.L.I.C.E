package com.alice.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) throws Exception {
        primaryStage = stage;
        stage.setTitle("A.L.I.C.E. - Sign In");
        stage.setResizable(true);
        stage.setMinWidth(460);
        stage.setMinHeight(560);
        loadScene("login.fxml");
        stage.show();
    }

    public static void loadScene(String fxml) throws Exception {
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
        if ("login.fxml".equals(fxml)) {
            primaryStage.setMinWidth(460);
            primaryStage.setMinHeight(560);
        } else {
            primaryStage.setMinWidth(900);
            primaryStage.setMinHeight(600);
        }
        primaryStage.sizeToScene();
        primaryStage.centerOnScreen();
    }

    public static Stage getStage() { return primaryStage; }

    public static void main(String[] args) { launch(args); }
}
