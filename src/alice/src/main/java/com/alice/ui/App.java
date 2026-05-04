package com.alice.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) throws Exception {
        primaryStage = stage;
        stage.setTitle("A.L.I.C.E");
        stage.setResizable(false);
        loadScene("login.fxml");
        stage.show();
    }

    public static void loadScene(String fxml) throws Exception {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("/fxml/" + fxml));
        Scene scene = new Scene(loader.load());
        scene.getStylesheets().add(App.class.getResource("/css/styles.css").toExternalForm());
        primaryStage.setScene(scene);
    }

    public static Stage getStage() { return primaryStage; }

    public static void main(String[] args) { launch(args); }
}
