package pl.marcinchwedczuk.javaaudio.gui.tools.example;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import java.io.IOException;
import java.util.Objects;

/**
 * View (FXML code-behind) of the example tool.
 */
public class ExampleToolView {
    static Parent load(ExampleToolViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(ExampleToolView.class.getResource("ExampleToolView.fxml"));
            loader.setControllerFactory(type -> new ExampleToolView(viewModel));
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final ExampleToolViewModel viewModel;

    @FXML private Label messageLabel;
    @FXML private Button okButton;

    public ExampleToolView(ExampleToolViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    @FXML
    private void initialize() {
        messageLabel.textProperty().bind(viewModel.messageProperty());
        okButton.setOnAction(e -> viewModel.ok());
    }
}
