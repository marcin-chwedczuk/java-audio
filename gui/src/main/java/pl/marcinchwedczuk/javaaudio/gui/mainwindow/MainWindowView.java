package pl.marcinchwedczuk.javaaudio.gui.mainwindow;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Objects;

/**
 * View (FXML code-behind) of the main window.
 * <p>
 * Contains no application logic: it only binds controls to the
 * {@link MainWindowViewModel} properties and forwards user actions
 * to the ViewModel commands.
 */
public class MainWindowView {
    public static MainWindowView showOn(Stage window, MainWindowViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(MainWindowView.class.getResource("MainWindowView.fxml"));
            loader.setControllerFactory(type -> new MainWindowView(viewModel));

            Scene scene = new Scene(loader.load());
            MainWindowView view = loader.getController();

            window.setTitle("Java Audio");
            window.setScene(scene);
            window.setResizable(false);

            window.show();

            return view;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final MainWindowViewModel viewModel;

    @FXML
    private Button button;

    @FXML
    private Label label;

    public MainWindowView(MainWindowViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    public MainWindowViewModel viewModel() {
        return viewModel;
    }

    @FXML
    private void initialize() {
        label.textProperty().bind(viewModel.messageProperty());
        button.setOnAction(event -> viewModel.click());
    }
}
