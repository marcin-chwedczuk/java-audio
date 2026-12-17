package pl.marcinchwedczuk.javaaudio.gui;

import javafx.application.Application;
import javafx.stage.Stage;
import pl.marcinchwedczuk.javaaudio.gui.mainwindow.MainWindowView;
import pl.marcinchwedczuk.javaaudio.gui.mainwindow.MainWindowViewModel;

/**
 * JavaFX App
 */
public class App extends Application {
    @Override
    public void start(Stage stage) {
        MainWindowView.showOn(stage, new MainWindowViewModel());
    }

    public static void main(String[] args) {
        launch();
    }
}
