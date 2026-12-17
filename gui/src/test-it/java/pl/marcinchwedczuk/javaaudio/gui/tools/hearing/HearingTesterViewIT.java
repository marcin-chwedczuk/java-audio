package pl.marcinchwedczuk.javaaudio.gui.tools.hearing;

import javafx.scene.control.ComboBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.javaaudio.gui.App;
import pl.marcinchwedczuk.javaaudio.gui.tools.hearing.HearingTesterViewModel.TestType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UI checks that do not play any audio (playback is covered by the ViewModel
 * tests with fake audio devices).
 */
public class HearingTesterViewIT {
    private final FxRobot robot = new FxRobot();

    @BeforeEach
    public void setup() throws Exception {
        ApplicationTest.launch(App.class);
        robot.doubleClickOn("#tool-hearing-tester");
        WaitForAsyncUtils.waitForFxEvents();
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void opens_in_setup_stage() {
        var root = robot.window("Hearing Tester").getScene().getRoot();

        assertThat(robot.from(root).lookup(".setup-pane").query().isVisible()).isTrue();
        assertThat(robot.from(root).lookup(".running-pane").query().isVisible()).isFalse();
        assertThat(robot.from(root).lookup("Play reference tone").tryQuery()).isPresent();
    }

    @Test
    public void sweep_level_is_shown_only_for_frequency_range_test() {
        var root = robot.window("Hearing Tester").getScene().getRoot();
        ComboBox<TestType> combo = robot.from(root).lookup(".settings .combo-box").query();
        var slider = robot.from(root).lookup(".settings .slider").query();

        assertThat(slider.isVisible()).isFalse();
        robot.interact(() -> combo.setValue(TestType.FREQUENCY_RANGE));
        assertThat(slider.isVisible()).isTrue();
    }
}
