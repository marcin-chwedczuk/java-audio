package pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;

import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import pl.marcinchwedczuk.javaaudio.domain.wave.Interpolation;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePreset;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelector;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

import static pl.marcinchwedczuk.javaaudio.gui.tools.tonegen.ToneGeneratorViewModel.MAX_FREQUENCY;
import static pl.marcinchwedczuk.javaaudio.gui.tools.tonegen.ToneGeneratorViewModel.MIN_FREQUENCY;

/**
 * View (FXML code-behind) of the Tone Generator.
 */
public class ToneGeneratorView {
    static Parent load(ToneGeneratorViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(ToneGeneratorView.class.getResource("ToneGeneratorView.fxml"));
            loader.setControllerFactory(type -> new ToneGeneratorView(viewModel));
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final ToneGeneratorViewModel viewModel;

    @FXML private ComboBox<WavePreset> presetCombo;
    @FXML private ComboBox<Interpolation> interpolationCombo;
    @FXML private WaveEditor waveEditor;
    @FXML private Slider frequencySlider;
    @FXML private TextField frequencyField;
    @FXML private Slider volumeSlider;
    @FXML private Label volumeLabel;
    @FXML private DeviceSelector outputSelector;
    @FXML private Button playButton;
    @FXML private Label errorLabel;

    private boolean updatingFrequency = false;

    public ToneGeneratorView(ToneGeneratorViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    @FXML
    private void initialize() {
        // Wave
        presetCombo.getItems().setAll(WavePreset.values());
        presetCombo.setButtonCell(namedCell(WavePreset::displayName, "Custom"));
        presetCombo.setCellFactory(list -> namedCell(WavePreset::displayName, "Custom"));
        presetCombo.valueProperty().bindBidirectional(viewModel.presetProperty());

        interpolationCombo.getItems().setAll(Interpolation.values());
        interpolationCombo.setButtonCell(namedCell(Interpolation::displayName, "Mixed"));
        interpolationCombo.setCellFactory(list -> namedCell(Interpolation::displayName, "Mixed"));
        interpolationCombo.valueProperty().bindBidirectional(viewModel.interpolationProperty());

        waveEditor.waveShapeProperty().bind(viewModel.shapeProperty());
        waveEditor.setActions(new WaveEditor.Actions() {
            @Override public void movePoint(int index, double x, double y) { viewModel.movePoint(index, x, y); }
            @Override public int addPoint(double x, double y) { return viewModel.addPoint(x, y); }
            @Override public boolean removePoint(int index) { return viewModel.removePoint(index); }
        });

        // Frequency: logarithmic slider + text field
        frequencySlider.setMin(Math.log10(MIN_FREQUENCY));
        frequencySlider.setMax(Math.log10(MAX_FREQUENCY));
        frequencySlider.valueProperty().addListener((obs, o, n) -> {
            if (updatingFrequency) return;
            double hz = Math.pow(10, n.doubleValue());
            // Round to a sensible precision for the current range.
            double step = hz < 100 ? 0.1 : 1;
            viewModel.setFrequency(Math.round(hz / step) * step);
        });
        frequencyField.setOnAction(e -> commitFrequencyField());
        frequencyField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) commitFrequencyField();
        });
        viewModel.frequencyProperty().addListener((obs, o, n) -> showFrequency(n.doubleValue()));
        showFrequency(viewModel.getFrequency());

        // Volume (ViewModel uses 0..1, slider 0..100 %)
        volumeSlider.setValue(viewModel.getVolume() * 100);
        volumeSlider.valueProperty().addListener((obs, o, n) -> viewModel.setVolume(n.doubleValue() / 100));
        viewModel.volumeProperty().addListener((obs, o, n) -> volumeSlider.setValue(n.doubleValue() * 100));
        volumeLabel.textProperty().bind(Bindings.createStringBinding(
                () -> String.format("%.0f %%", viewModel.getVolume() * 100),
                viewModel.volumeProperty()));

        // Output & playback
        outputSelector.bind(viewModel.outputDevice());

        playButton.textProperty().bind(Bindings.when(viewModel.playingProperty())
                .then("Stop").otherwise("Play"));
        playButton.setOnAction(e -> viewModel.togglePlay());

        errorLabel.textProperty().bind(viewModel.errorMessageProperty());
    }

    private void commitFrequencyField() {
        try {
            String text = frequencyField.getText().trim().replace(',', '.');
            viewModel.setFrequency(Double.parseDouble(text));
        } catch (NumberFormatException e) {
            // Invalid input: fall through and show the current value again.
        }
        showFrequency(viewModel.getFrequency());
    }

    private void showFrequency(double hz) {
        updatingFrequency = true;
        try {
            frequencySlider.setValue(Math.log10(hz));
            frequencyField.setText(String.format(Locale.ROOT, hz < 100 ? "%.1f" : "%.0f", hz));
        } finally {
            updatingFrequency = false;
        }
    }

    private static <T> ListCell<T> namedCell(Function<T, String> name, String nullText) {
        return new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? nullText : name.apply(item));
            }
        };
    }
}
