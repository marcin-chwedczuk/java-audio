package pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;

import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.FrequencyAxis;
import pl.marcinchwedczuk.javaaudio.gui.App;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UI checks that do not record any audio (recording is covered by the
 * ViewModel tests with fake audio devices).
 */
public class SpectrumAnalyzerViewIT {
    private final FxRobot robot = new FxRobot();

    @BeforeEach
    public void setup() throws Exception {
        ApplicationTest.launch(App.class);
        robot.doubleClickOn("#tool-spectrum-analyzer");
        WaitForAsyncUtils.waitForFxEvents();
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void opens_with_empty_spectrogram_and_does_not_record() {
        var root = robot.window("Spectrum Analyzer").getScene().getRoot();

        Spectrogram spectrogram = robot.from(root).lookup(".spectrogram").query();
        assertThat(spectrogram.getWidth()).isGreaterThan(300);
        Button start = robot.from(root).lookup(".start-button").query();
        assertThat(start.getText()).isEqualTo("Start");
    }

    @Test
    public void frequency_axis_can_be_switched() {
        var root = robot.window("Spectrum Analyzer").getScene().getRoot();
        ComboBox<FrequencyAxis.Scale> scale = robot.from(root).lookup((ComboBox<?> c) ->
                c.getValue() instanceof FrequencyAxis.Scale).query();

        assertThat(scale.getValue()).isEqualTo(FrequencyAxis.Scale.LOG);
        robot.interact(() -> scale.setValue(FrequencyAxis.Scale.LINEAR));
        robot.interact(() -> scale.getScene().getWindow().setWidth(700));  // relayout + redraw
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(scale.getValue()).isEqualTo(FrequencyAxis.Scale.LINEAR);
    }
}
