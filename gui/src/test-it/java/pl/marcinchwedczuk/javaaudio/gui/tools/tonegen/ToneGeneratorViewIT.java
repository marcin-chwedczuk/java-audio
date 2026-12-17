package pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;

import javafx.geometry.Point2D;
import javafx.scene.control.ComboBox;
import javafx.scene.input.MouseButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePoint;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePreset;
import pl.marcinchwedczuk.javaaudio.domain.wave.WaveShape;
import pl.marcinchwedczuk.javaaudio.gui.App;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class ToneGeneratorViewIT {
    private final FxRobot robot = new FxRobot();
    private WaveEditor editor;

    @BeforeEach
    public void setup() throws Exception {
        ApplicationTest.launch(App.class);
        robot.doubleClickOn("#tool-tone-generator");
        WaitForAsyncUtils.waitForFxEvents();

        var root = robot.window("Tone Generator").getScene().getRoot();
        editor = robot.from(root).lookup(".wave-editor").query();
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void starts_with_sine() {
        assertThat(shape()).isEqualTo(WavePreset.SINE.shape());
        assertThat(robot.lookup(".play-button").queryButton().getText()).isEqualTo("Play");
    }

    @Test
    public void choosing_a_preset_changes_the_wave() {
        ComboBox<WavePreset> presets = robot.lookup(".wave-toolbar .combo-box").query();

        robot.interact(() -> presets.setValue(WavePreset.SQUARE));

        assertThat(shape()).isEqualTo(WavePreset.SQUARE.shape());
    }

    @Test
    public void dragging_a_point_moves_it() {
        // Triangle: (0,0) (0.25,1) (0.75,-1) (1,0)
        robot.interact(() -> robot.lookup(".wave-toolbar .combo-box").<ComboBox<WavePreset>>query()
                .setValue(WavePreset.TRIANGLE));

        robot.drag(screen(0.25, 1.0), MouseButton.PRIMARY).dropTo(screen(0.25, 0.5));

        WavePoint moved = shape().point(1);
        assertThat(moved.x()).isCloseTo(0.25, within(0.02));
        assertThat(moved.y()).isCloseTo(0.5, within(0.02));
    }

    @Test
    public void double_click_adds_and_right_click_removes_a_point() {
        robot.interact(() -> robot.lookup(".wave-toolbar .combo-box").<ComboBox<WavePreset>>query()
                .setValue(WavePreset.TRIANGLE));

        robot.moveTo(screen(0.5, 0.6)).doubleClickOn(MouseButton.PRIMARY);
        assertThat(shape().pointCount()).isEqualTo(5);
        assertThat(shape().point(2).y()).isCloseTo(0.6, within(0.02));

        robot.moveTo(screen(0.5, 0.6)).clickOn(MouseButton.SECONDARY);
        assertThat(shape().pointCount()).isEqualTo(4);
    }

    @Test
    public void endpoints_cannot_be_removed() {
        robot.moveTo(screen(0.0, 0.0)).clickOn(MouseButton.SECONDARY);

        assertThat(shape().pointCount()).isEqualTo(WavePreset.SINE.shape().pointCount());
    }

    private WaveShape shape() {
        return editor.waveShapeProperty().get();
    }

    /** Screen coordinates of a wave point, matching the editor's layout. */
    private Point2D screen(double x, double y) {
        double padding = 12, preview = 0.25;
        double w = editor.getWidth() - 2 * padding, h = editor.getHeight() - 2 * padding;
        double lx = padding + x / (1 + preview) * w;
        double ly = padding + (1 - y) / 2 * h;
        return editor.localToScreen(lx, ly);
    }
}
