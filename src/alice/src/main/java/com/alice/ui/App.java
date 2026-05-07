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
        stage.setTitle("A.L.I.C.E. — Sign In");
        stage.setResizable(true);
        stage.setMinWidth(460);
        stage.setMinHeight(560);
        loadScene("login.fxml");
        stage.show();
    }

    public static void loadScene(String fxml) throws Exception {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("/fxml/" + fxml));
        Parent root = loader.load();
        Scene scene = new Scene(root);
        scene.getStylesheets().add(App.class.getResource("/css/styles.css").toExternalForm());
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
