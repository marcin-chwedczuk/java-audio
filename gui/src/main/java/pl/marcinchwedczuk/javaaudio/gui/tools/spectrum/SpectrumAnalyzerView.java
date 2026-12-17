package pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;

import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.util.StringConverter;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.ColorMap;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.FrequencyAxis;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelector;
import pl.marcinchwedczuk.javaaudio.gui.tools.spectrum.SpectrumAnalyzerViewModel.Speed;

import java.io.IOException;
import java.util.Locale;
import java.util.function.Function;

/**
 * View (FXML code-behind) of the Spectrum Analyzer.
 */
public class SpectrumAnalyzerView {
    static Parent load(SpectrumAnalyzerViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(SpectrumAnalyzerView.class.getResource("SpectrumAnalyzerView.fxml"));
            loader.setControllerFactory(type -> new SpectrumAnalyzerView(viewModel));
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final SpectrumAnalyzerViewModel viewModel;

    @FXML private DeviceSelector inputDevice;
    @FXML private Button startButton;
    @FXML private ComboBox<Integer> fftSize;
    @FXML private ComboBox<FrequencyAxis.Scale> scale;
    @FXML private ComboBox<ColorMap> colorMap;
    @FXML private ComboBox<Speed> speed;
    @FXML private Slider floorDb;
    @FXML private Label floorDbText;
    @FXML private Slider ceilingDb;
    @FXML private Label ceilingDbText;
    @FXML private ToggleButton pauseButton;
    @FXML private Spectrogram spectrogram;
    @FXML private Label hint;
    @FXML private Label error;
    @FXML private Label peak;
    @FXML private Label info;

    SpectrumAnalyzerView(SpectrumAnalyzerViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @FXML
    private void initialize() {
        inputDevice.bind(viewModel.inputDevice());

        startButton.textProperty().bind(Bindings.when(viewModel.runningProperty())
                .then("Stop").otherwise("Start"));

        fftSize.getItems().setAll(SpectrumAnalyzerViewModel.FFT_SIZES);
        fftSize.valueProperty().bindBidirectional(viewModel.fftSizeProperty());

        setupEnumCombo(scale, FrequencyAxis.Scale.values(), FrequencyAxis.Scale::displayName);
        scale.valueProperty().bindBidirectional(viewModel.scaleProperty());
        setupEnumCombo(colorMap, ColorMap.values(), ColorMap::displayName);
        colorMap.valueProperty().bindBidirectional(viewModel.colorMapProperty());
        setupEnumCombo(speed, Speed.values(), Speed::displayName);
        speed.valueProperty().bindBidirectional(viewModel.speedProperty());

        setupDbSlider(floorDb, floorDbText, SpectrumAnalyzerViewModel.MIN_FLOOR_DB,
                SpectrumAnalyzerViewModel.MAX_CEILING_DB - SpectrumAnalyzerViewModel.MIN_RANGE_DB);
        floorDb.valueProperty().bindBidirectional(viewModel.floorDbProperty());
        setupDbSlider(ceilingDb, ceilingDbText,
                SpectrumAnalyzerViewModel.MIN_FLOOR_DB + SpectrumAnalyzerViewModel.MIN_RANGE_DB,
                SpectrumAnalyzerViewModel.MAX_CEILING_DB);
        ceilingDb.valueProperty().bindBidirectional(viewModel.ceilingDbProperty());

        pauseButton.selectedProperty().bindBidirectional(viewModel.pausedProperty());
        pauseButton.disableProperty().bind(viewModel.runningProperty().not());

        spectrogram.bind(viewModel);

        hint.textProperty().bind(viewModel.hintProperty());
        hint.visibleProperty().bind(viewModel.hintProperty().isNotEmpty());
        hint.managedProperty().bind(hint.visibleProperty());
        error.textProperty().bind(viewModel.errorMessageProperty());
        error.visibleProperty().bind(viewModel.errorMessageProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());

        peak.textProperty().bind(viewModel.peakProperty());
        info.textProperty().bind(Bindings.createStringBinding(() -> {
            String format = viewModel.getStreamFormat();
            String res = "Resolution: " + viewModel.getResolution();
            return format.isEmpty() ? res : format + "  ·  " + res;
        }, viewModel.streamFormatProperty(), viewModel.resolutionProperty()));
    }

    @FXML
    private void toggleRunning() {
        viewModel.toggleRunning();
    }

    @FXML
    private void clear() {
        viewModel.clear();
    }

    private static <T> void setupEnumCombo(ComboBox<T> combo, T[] values, Function<T, String> name) {
        combo.getItems().setAll(values);
        combo.setConverter(new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? "" : name.apply(value); }
            @Override public T fromString(String s) { throw new UnsupportedOperationException(); }
        });
    }

    private static void setupDbSlider(Slider slider, Label text, double min, double max) {
        slider.setMin(min);
        slider.setMax(max);
        slider.setBlockIncrement(5);
        slider.setMajorTickUnit(10);
        slider.setMinorTickCount(1);
        slider.setSnapToTicks(true);
        text.textProperty().bind(Bindings.createStringBinding(
                () -> String.format(Locale.ROOT, "%.0f dBFS", slider.getValue()), slider.valueProperty()));
    }
}
