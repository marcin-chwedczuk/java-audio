package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.javaaudio.gui.App;

import static org.assertj.core.api.Assertions.assertThat;

/** UI checks that do not record audio (recording is covered by the ViewModel tests). */
public class VoicePitchViewIT {
    private final FxRobot robot = new FxRobot();

    @BeforeEach
    public void setup() throws Exception {
        ApplicationTest.launch(App.class);
        robot.doubleClickOn("#tool-voice-pitch");
        WaitForAsyncUtils.waitForFxEvents();
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void opens_idle_with_gauge_and_trace() {
        var root = robot.window("Voice Pitch").getScene().getRoot();

        PitchGauge gauge = robot.from(root).lookup(".pitch-gauge").query();
        PitchTraceChart trace = robot.from(root).lookup(".pitch-trace").query();
        assertThat(gauge.getWidth()).isGreaterThan(200);
        assertThat(trace.getHeight()).isGreaterThan(100);

        Button start = robot.from(root).lookup(".start-button").query();
        assertThat(start.getText()).isEqualTo("Start");
        Label pitch = robot.from(root).lookup(".readout .pitch").query();
        assertThat(pitch.getText()).isEqualTo("-");
    }
}
