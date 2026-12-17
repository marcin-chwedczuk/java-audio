package pl.marcinchwedczuk.javaaudio.gui.tools.scope;

import javafx.scene.control.Button;
import javafx.scene.control.Slider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.javaaudio.gui.App;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** UI checks that do not record audio (recording is covered by the ViewModel tests). */
public class OscilloscopeViewIT {
    private final FxRobot robot = new FxRobot();

    @BeforeEach
    public void setup() throws Exception {
        ApplicationTest.launch(App.class);
        robot.doubleClickOn("#tool-oscilloscope");
        WaitForAsyncUtils.waitForFxEvents();
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void opens_stopped() {
        var root = robot.window("Oscilloscope").getScene().getRoot();
        ScopeScreen screen = robot.from(root).lookup(".scope-screen").query();
        assertThat(screen.getWidth()).isGreaterThan(300);
        Button run = robot.from(root).lookup(".run-button").query();
        assertThat(run.getText()).isEqualTo("Run");
    }

    @Test
    public void dragging_on_screen_sets_trigger_level() {
        var root = robot.window("Oscilloscope").getScene().getRoot();
        ScopeScreen screen = robot.from(root).lookup(".scope-screen").query();
        Slider level = robot.from(root).lookup(".slider").query();

        var bounds = screen.localToScreen(screen.getBoundsInLocal());
        // A quarter from the top = +0.5 FS at the default 0.25 FS/div (screen is +-1 FS).
        robot.drag(bounds.getCenterX(), bounds.getCenterY())
             .dropTo(bounds.getCenterX(), bounds.getMinY() + bounds.getHeight() / 4);

        assertThat(level.getValue()).isCloseTo(0.5, within(0.02));
    }
}
