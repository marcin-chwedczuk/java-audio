package pl.marcinchwedczuk.javaaudio.gui.tools.scope;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.util.StringConverter;
import pl.marcinchwedczuk.javaaudio.domain.scope.TriggerEdge;
import pl.marcinchwedczuk.javaaudio.domain.scope.TriggerMode;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelector;
import pl.marcinchwedczuk.javaaudio.gui.tools.scope.OscilloscopeViewModel.MeasurementRow;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * View (FXML code-behind) of the Oscilloscope.
 */
public class OscilloscopeView {
    static Parent load(OscilloscopeViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(OscilloscopeView.class.getResource("OscilloscopeView.fxml"));
            loader.setControllerFactory(type -> new OscilloscopeView(viewModel));
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final OscilloscopeViewModel viewModel;

    @FXML private DeviceSelector inputDevice;
    @FXML private ScopeScreen screen;
    @FXML private TableView<MeasurementRow> measurements;
    @FXML private TableColumn<MeasurementRow, String> channelColumn;
    @FXML private TableColumn<MeasurementRow, String> frequencyColumn;
    @FXML private TableColumn<MeasurementRow, String> periodColumn;
    @FXML private TableColumn<MeasurementRow, String> peakToPeakColumn;
    @FXML private TableColumn<MeasurementRow, String> rmsColumn;
    @FXML private TableColumn<MeasurementRow, String> dcColumn;
    @FXML private TableColumn<MeasurementRow, String> dutyColumn;
    @FXML private Button runButton;
    @FXML private ComboBox<Double> timePerDiv;
    @FXML private ComboBox<Double> fsPerDiv;
    @FXML private CheckBox channel1;
    @FXML private CheckBox channel2;
    @FXML private ComboBox<TriggerMode> triggerMode;
    @FXML private ComboBox<Integer> triggerChannel;
    @FXML private ComboBox<TriggerEdge> triggerEdge;
    @FXML private Label triggerLevelText;
    @FXML private Slider triggerLevel;
    @FXML private Label hint;
    @FXML private Label error;
    @FXML private Label info;

    OscilloscopeView(OscilloscopeViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @FXML
    private void initialize() {
        inputDevice.bind(viewModel.inputDevice());
        screen.bind(viewModel);

        runButton.textProperty().bind(Bindings.when(viewModel.runningProperty()).then("Stop").otherwise("Run"));

        setupCombo(timePerDiv, OscilloscopeViewModel.TIME_PER_DIV, OscilloscopeViewModel::formatDivision);
        timePerDiv.valueProperty().bindBidirectional(viewModel.timePerDivProperty());
        setupCombo(fsPerDiv, OscilloscopeViewModel.FS_PER_DIV, OscilloscopeViewModel::formatFsDivision);
        fsPerDiv.valueProperty().bindBidirectional(viewModel.fsPerDivProperty());

        channel1.selectedProperty().bindBidirectional(viewModel.channel1VisibleProperty());
        channel2.selectedProperty().bindBidirectional(viewModel.channel2VisibleProperty());
        channel2.disableProperty().bind(viewModel.channelCountProperty().lessThan(2));

        setupCombo(triggerMode, List.of(TriggerMode.values()), TriggerMode::displayName);
        triggerMode.valueProperty().bindBidirectional(viewModel.triggerModeProperty());
        setupCombo(triggerEdge, List.of(TriggerEdge.values()), TriggerEdge::displayName);
        triggerEdge.valueProperty().bindBidirectional(viewModel.triggerEdgeProperty());
        setupCombo(triggerChannel, List.of(0, 1), c -> "CH" + (c + 1));
        triggerChannel.valueProperty().bindBidirectional(viewModel.triggerChannelProperty());
        viewModel.channelCountProperty().addListener((obs, o, n) ->
                triggerChannel.getItems().setAll(n.intValue() >= 2 ? List.of(0, 1) : List.of(0)));

        // The level slider spans the visible screen height, so it is precise at every amplitude/div.
        triggerLevel.minProperty().bind(Bindings.createDoubleBinding(
                () -> -viewModel.screenAmplitude(), viewModel.fsPerDivProperty()));
        triggerLevel.maxProperty().bind(Bindings.createDoubleBinding(
                viewModel::screenAmplitude, viewModel.fsPerDivProperty()));
        triggerLevel.valueProperty().bindBidirectional(viewModel.triggerLevelProperty());
        triggerLevelText.textProperty().bind(Bindings.createStringBinding(
                () -> String.format(Locale.ROOT, "%+.4f FS", viewModel.getTriggerLevel()),
                viewModel.triggerLevelProperty()));

        channelColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().channel()));
        frequencyColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().frequency()));
        periodColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().period()));
        peakToPeakColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().peakToPeak()));
        rmsColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().rms()));
        dcColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().dc()));
        dutyColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().duty()));
        measurements.setPlaceholder(new Label("Press Run to start measuring."));
        viewModel.measurementsProperty().addListener((obs, o, n) -> measurements.getItems().setAll(n));

        hint.textProperty().bind(viewModel.hintProperty());
        hint.visibleProperty().bind(viewModel.hintProperty().isNotEmpty());
        hint.managedProperty().bind(hint.visibleProperty());
        error.textProperty().bind(viewModel.errorMessageProperty());
        error.visibleProperty().bind(viewModel.errorMessageProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
        info.textProperty().bind(Bindings.createStringBinding(() -> {
            String format = viewModel.getStreamFormat();
            return (format.isEmpty() ? "" : format + "  ·  ")
                    + "Amplitudes in FS: 1.0 = the loudest level the input can record (0 dBFS).";
        }, viewModel.streamFormatProperty()));
    }

    @FXML
    private void toggleRunning() {
        viewModel.toggleRunning();
    }

    @FXML
    private void single() {
        viewModel.single();
    }

    @FXML
    private void autoSet() {
        viewModel.autoSet();
    }

    private static <T> void setupCombo(ComboBox<T> combo, List<T> values, Function<T, String> name) {
        combo.getItems().setAll(values);
        combo.setConverter(new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? "" : name.apply(value); }
            @Override public T fromString(String s) { throw new UnsupportedOperationException(); }
        });
    }
}
