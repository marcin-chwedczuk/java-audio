package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import pl.marcinchwedczuk.javaaudio.domain.pitch.VoiceRange;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelector;

import java.io.IOException;
import java.util.Locale;

/**
 * View (FXML code-behind) of the Voice Pitch analyzer.
 */
public class VoicePitchView {
    static Parent load(VoicePitchViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(VoicePitchView.class.getResource("VoicePitchView.fxml"));
            loader.setControllerFactory(type -> new VoicePitchView(viewModel));
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final VoicePitchViewModel viewModel;

    @FXML private DeviceSelector inputDevice;
    @FXML private Button startButton;
    @FXML private ProgressBar inputLevel;
    @FXML private PitchGauge gauge;
    @FXML private Label pitchText;
    @FXML private Label noteText;
    @FXML private Label rangeText;
    @FXML private Label voicedTime;
    @FXML private Label median;
    @FXML private Label spread;
    @FXML private ProgressBar maleShare;
    @FXML private Label maleShareText;
    @FXML private ProgressBar androgynousShare;
    @FXML private Label androgynousShareText;
    @FXML private ProgressBar femaleShare;
    @FXML private Label femaleShareText;
    @FXML private PitchTraceChart trace;
    @FXML private Label hint;
    @FXML private Label error;

    VoicePitchView(VoicePitchViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @FXML
    private void initialize() {
        inputDevice.bind(viewModel.inputDevice());
        startButton.textProperty().bind(Bindings.when(viewModel.runningProperty())
                .then("Stop").otherwise("Start"));
        inputLevel.progressProperty().bind(viewModel.inputLevelProperty());

        viewModel.pitchHzProperty().addListener((obs, o, n) -> gauge.setPitchHz(n.doubleValue()));
        pitchText.textProperty().bind(viewModel.pitchTextProperty());
        noteText.textProperty().bind(viewModel.noteTextProperty());
        viewModel.rangeProperty().addListener((obs, o, n) -> showRange(n));
        showRange(viewModel.getRange());

        voicedTime.textProperty().bind(viewModel.voicedTimeProperty());
        median.textProperty().bind(viewModel.medianProperty());
        spread.textProperty().bind(viewModel.spreadProperty());
        bindShare(maleShare, maleShareText, viewModel.maleShareProperty());
        bindShare(androgynousShare, androgynousShareText, viewModel.androgynousShareProperty());
        bindShare(femaleShare, femaleShareText, viewModel.femaleShareProperty());

        viewModel.traceVersionProperty().addListener((obs, o, n) ->
                trace.setTrace(viewModel.trace(), viewModel.traceNow()));

        hint.textProperty().bind(viewModel.hintProperty());
        hint.visibleProperty().bind(viewModel.hintProperty().isNotEmpty());
        hint.managedProperty().bind(hint.visibleProperty());
        error.textProperty().bind(viewModel.errorMessageProperty());
        error.visibleProperty().bind(viewModel.errorMessageProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
    }

    private void showRange(VoiceRange range) {
        rangeText.getStyleClass().removeAll("male", "androgynous", "female");
        if (range == null) {
            rangeText.setText("");
        } else {
            rangeText.setText(range.displayName());
            rangeText.getStyleClass().add(range.name().toLowerCase(Locale.ROOT));
        }
    }

    private static void bindShare(ProgressBar bar, Label text, ReadOnlyDoubleProperty share) {
        bar.progressProperty().bind(share);
        text.textProperty().bind(Bindings.createStringBinding(
                () -> String.format(Locale.ROOT, "%.0f%%", share.get() * 100), share));
    }

    @FXML
    private void toggleRunning() {
        viewModel.toggleRunning();
    }

    @FXML
    private void reset() {
        viewModel.reset();
    }
}
