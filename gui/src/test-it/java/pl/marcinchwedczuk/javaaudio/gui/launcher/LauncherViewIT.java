package pl.marcinchwedczuk.javaaudio.gui.launcher;

import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;
import pl.marcinchwedczuk.javaaudio.gui.App;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class LauncherViewIT {
    private final FxRobot robot = new FxRobot();

    @BeforeEach
    public void setup() throws Exception {
        ApplicationTest.launch(App.class);
    }

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    @Test
    public void shows_example_tool_and_status_bar() {
        assertThat(robot.lookup("#tool-example .tool-name").queryLabeled().getText())
                .isEqualTo("Example Tool");

        assertThat(robot.lookup(".status-bar .label").queryLabeled().getText())
                .isEqualTo("6 tool(s)");
    }

    @Test
    public void double_click_opens_a_new_window_each_time() {
        robot.doubleClickOn("#tool-example");
        robot.clickOn(robot.window("Java Audio"));
        robot.doubleClickOn("#tool-example");
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(windowTitles())
                .contains("Example Tool", "Example Tool #2");
    }

    @Test
    public void enter_opens_selected_tool_and_ok_works() {
        robot.clickOn("#tool-example");
        assertThat(robot.lookup(".status-bar .label").queryLabeled().getText())
                .isEqualTo("An example tool with a single OK button.");

        robot.type(KeyCode.ENTER);
        WaitForAsyncUtils.waitForFxEvents();

        var toolRoot = robot.window("Example Tool").getScene().getRoot();
        robot.clickOn(robot.from(toolRoot).lookup(".button").queryButton());

        assertThat(robot.from(toolRoot).lookup(".label").queryLabeled().getText())
                .isEqualTo("OK pressed 1 time(s)");
    }

    @Test
    public void closing_launcher_closes_tool_windows() {
        robot.doubleClickOn("#tool-example");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(windowTitles()).contains("Example Tool");

        robot.interact(() -> robot.window("Java Audio").hide());

        assertThat(windowTitles()).doesNotContain("Example Tool");
    }

    private static List<String> windowTitles() {
        return Window.getWindows().stream()
                .filter(w -> w instanceof Stage)
                .map(w -> ((Stage) w).getTitle())
                .toList();
    }
}
